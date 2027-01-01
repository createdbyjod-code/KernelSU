#include "ksu.h"
#include "linux/cred.h"
#include "linux/namei.h"
#include "util.h"
#include <linux/err.h>
#include <linux/fs.h>
#include <linux/list.h>
#include <linux/slab.h>
#include <linux/string.h>
#include <linux/types.h>
#include <linux/version.h>

#include "policy/allowlist.h"
#include "policy/uid_policy.h"
#include "manager/apk_sign.h"
#include "klog.h" // IWYU pragma: keep
#include "manager/manager_identity.h"
#include "manager/throne_tracker.h"

static DEFINE_MUTEX(throne_tracker_mutex);

uid_t ksu_manager_appid = KSU_INVALID_APPID;
uid_t ksu_manager_appids[KSU_MAX_MANAGER_APPIDS] = { [0 ... KSU_MAX_MANAGER_APPIDS - 1] = KSU_INVALID_APPID };
size_t ksu_manager_appid_count;

void ksu_set_manager_appids(const uid_t *appids, size_t count)
{
    uid_t new_primary = KSU_INVALID_APPID;
    uid_t normalized[KSU_MAX_MANAGER_APPIDS];
    size_t new_count = 0;
    bool changed = false;
    size_t i, j;

    if (appids) {
        for (i = 0; i < count && new_count < KSU_MAX_MANAGER_APPIDS; i++) {
            uid_t appid = appids[i];
            bool dup = false;

            if (appid == KSU_INVALID_APPID)
                continue;
            appid %= KSU_PER_USER_RANGE;
            for (j = 0; j < new_count; j++) {
                if (normalized[j] == appid) {
                    dup = true;
                    break;
                }
            }
            if (!dup)
                normalized[new_count++] = appid;
        }
    }

    if (new_count > 0)
        new_primary = normalized[0];

    mutex_lock(&ksu_uid_policy_mutex);
    if (ksu_manager_appid != new_primary || ksu_manager_appid_count != new_count) {
        changed = true;
    } else {
        for (i = 0; i < new_count; i++) {
            if (ksu_manager_appids[i] != normalized[i]) {
                changed = true;
                break;
            }
        }
    }

    if (changed) {
        if (new_count == 0) {
            WRITE_ONCE(ksu_manager_appid, KSU_INVALID_APPID);
            WRITE_ONCE(ksu_manager_appid_count, 0);
            smp_wmb();
            for (i = 0; i < KSU_MAX_MANAGER_APPIDS; i++)
                WRITE_ONCE(ksu_manager_appids[i], KSU_INVALID_APPID);
        } else {
            for (i = 0; i < new_count; i++)
                WRITE_ONCE(ksu_manager_appids[i], normalized[i]);
            for (i = new_count; i < KSU_MAX_MANAGER_APPIDS; i++)
                WRITE_ONCE(ksu_manager_appids[i], KSU_INVALID_APPID);
            WRITE_ONCE(ksu_manager_appid_count, new_count);
            smp_wmb();
            WRITE_ONCE(ksu_manager_appid, new_primary);
        }
        ksu_uid_policy_changed();
    }
    mutex_unlock(&ksu_uid_policy_mutex);

    if (changed)
        ksu_uid_policy_notify();
}

void ksu_set_manager_appid(uid_t appid)
{
    if (appid == KSU_INVALID_APPID) {
        ksu_set_manager_appids(NULL, 0);
        return;
    }
    ksu_set_manager_appids(&appid, 1);
}

#define DATA_PATH_LEN 384 // 384 is enough for /data/app/<package>/base.apk

#define SYSTEM_PACKAGES_LIST_PATH "/data/system/packages.list"

struct uid_data {
    struct list_head list;
    u32 uid;
    char package[KSU_MAX_PACKAGE_NAME];
};

struct manager_candidate {
    uid_t uid;
    char package[KSU_MAX_PACKAGE_NAME];
};

struct manager_cache_entry {
    uid_t uid;
    char package[KSU_MAX_PACKAGE_NAME];
    char apk_path[DATA_PATH_LEN];
};

static struct manager_cache_entry verified_managers[KSU_MAX_MANAGER_APPIDS];
static size_t verified_manager_count;
static struct manager_candidate last_candidates[KSU_MAX_MANAGER_APPIDS];
static size_t last_candidate_count;
static bool last_candidates_truncated;
static struct manager_cache_entry scan_verified[KSU_MAX_MANAGER_APPIDS];
static struct manager_candidate cur_candidates[KSU_MAX_MANAGER_APPIDS];

static bool is_manager_package(const char *pkg)
{
    static const char *const allowed_pkgs[] = {
        KSU_PACKAGE_NAME,
        "io.github.createdbyjodcode.manager.twitch",
        "io.github.createdbyjodcode.manager.chunqiu",
        "io.github.createdbyjodcode.manager.netmirror",
        "io.github.createdbyjodcode.manager.reddit",
        "io.github.createdbyjodcode.manager.kick",
        /* TycoOn v37 branded manager package identities. Keep APK v2
         * certificate verification in is_manager_apk() as the trust gate. */
        "tv.twitch.android.app",
        "com.chunqiunativecheck",
        "app.netmirror.nmv2",
        "com.reddit.frontpage",
        "com.kick.streaming",
    };
    size_t i;

    if (!pkg)
        return false;
    for (i = 0; i < sizeof(allowed_pkgs) / sizeof(allowed_pkgs[0]); i++) {
        if (strncmp(pkg, allowed_pkgs[i], KSU_MAX_PACKAGE_NAME) == 0)
            return true;
    }
    return false;
}

static bool get_uid_for_package(const char *pkg, struct list_head *uid_data, uid_t *out_uid)
{
    struct uid_data *np;

    if (!pkg || !out_uid)
        return false;
    list_for_each_entry (np, uid_data, list) {
        if (strncmp(np->package, pkg, KSU_MAX_PACKAGE_NAME) == 0) {
            *out_uid = np->uid;
            return true;
        }
    }
    return false;
}

static void record_verified_manager(const char *apk_dir, const char *apk_path, struct list_head *uid_data,
                                    struct manager_cache_entry *verified, size_t *verified_count)
{
    char pkg[KSU_MAX_PACKAGE_NAME];
    uid_t uid;
    size_t i;

    if (get_pkg_from_apk_dir_path(pkg, apk_dir) < 0) {
        pr_err("Failed to get package name from verified apk dir: %s\n", apk_dir);
        return;
    }
    if (!get_uid_for_package(pkg, uid_data, &uid)) {
        pr_warn("Verified manager pkg %s not found in packages.list\n", pkg);
        return;
    }

    for (i = 0; i < *verified_count; i++) {
        if (verified[i].uid == uid % KSU_PER_USER_RANGE &&
            strncmp(verified[i].package, pkg, KSU_MAX_PACKAGE_NAME) == 0) {
            return;
        }
    }

    if (*verified_count >= KSU_MAX_MANAGER_APPIDS) {
        pr_warn("Too many verified manager packages, skipping %s (uid=%u)\n", pkg, uid);
        return;
    }

    verified[*verified_count].uid = uid % KSU_PER_USER_RANGE;
    strscpy(verified[*verified_count].package, pkg, KSU_MAX_PACKAGE_NAME);
    strscpy(verified[*verified_count].apk_path, apk_path, DATA_PATH_LEN);
    (*verified_count)++;
    pr_info("Verified manager: uid=%u pkg=%s path=%s\n", uid, pkg, apk_path);
}

struct data_path {
    char dirpath[DATA_PATH_LEN];
    int depth;
    struct list_head list;
};

struct my_dir_context {
    struct dir_context ctx;
    struct list_head *data_path_list;
    char *parent_dir;
    void *private_data;
    int depth;
};
// https://docs.kernel.org/filesystems/porting.html
// filldir_t (readdir callbacks) calling conventions have changed. Instead of returning 0 or -E... it returns bool now. false means "no more" (as -E... used to) and true - "keep going" (as 0 in old calling conventions). Rationale: callers never looked at specific -E... values anyway. -> iterate_shared() instances require no changes at all, all filldir_t ones in the tree converted.
#if LINUX_VERSION_CODE >= KERNEL_VERSION(6, 1, 0)
#define FILLDIR_RETURN_TYPE bool
#define FILLDIR_ACTOR_CONTINUE true
#define FILLDIR_ACTOR_STOP false
#else
#define FILLDIR_RETURN_TYPE int
#define FILLDIR_ACTOR_CONTINUE 0
#define FILLDIR_ACTOR_STOP -EINVAL
#endif

static bool maybe_manager_apk_dir(const char *path)
{
    _Static_assert(sizeof(KSU_PACKAGE_NAME) < KSU_MAX_PACKAGE_NAME, "KSU_PACKAGE_NAME too long!");
    char pkg[KSU_MAX_PACKAGE_NAME];
    if (get_pkg_from_apk_dir_path(pkg, path) < 0) {
        pr_err("Failed to get package name from apk dir path: %s\n", path);
        return false;
    }

    // pkg is `<real package>`
    return is_manager_package(pkg);
}

static FILLDIR_RETURN_TYPE my_actor(struct dir_context *ctx, const char *name, int namelen, loff_t off, u64 ino,
                                    unsigned int d_type)
{
    struct my_dir_context *my_ctx = container_of(ctx, struct my_dir_context, ctx);

    // we put the apk path we collected here
    char *candidate_path = (char *)my_ctx->private_data;

    char dirpath[DATA_PATH_LEN];

    if (!strncmp(name, "..", namelen) || !strncmp(name, ".", namelen))
        return FILLDIR_ACTOR_CONTINUE; // Skip "." and ".."

    if (d_type == DT_DIR && namelen >= 8 && !strncmp(name, "vmdl", 4) && !strncmp(name + namelen - 4, ".tmp", 4)) {
        pr_info("Skipping directory: %.*s\n", namelen, name);
        return FILLDIR_ACTOR_CONTINUE; // Skip staging package
    }

    if (snprintf(dirpath, DATA_PATH_LEN, "%s/%.*s", my_ctx->parent_dir, namelen, name) >= DATA_PATH_LEN) {
        pr_err("Path too long: %s/%.*s\n", my_ctx->parent_dir, namelen, name);
        return FILLDIR_ACTOR_CONTINUE;
    }

    if (d_type == DT_DIR && my_ctx->depth > 0) {
        struct data_path *data = kzalloc(sizeof(struct data_path), GFP_KERNEL);

        if (!data) {
            pr_err("Failed to allocate memory for %s\n", dirpath);
            return FILLDIR_ACTOR_CONTINUE;
        }

        strscpy(data->dirpath, dirpath, DATA_PATH_LEN);
        data->depth = my_ctx->depth - 1;
        list_add_tail(&data->list, my_ctx->data_path_list);

        return FILLDIR_ACTOR_CONTINUE;
    }

    // now put this on candidate_path (cache only after signature verification passes)
    if (d_type == DT_REG && namelen == 8 && !memcmp(name, "base.apk", 8)) {
        if (maybe_manager_apk_dir(my_ctx->parent_dir)) {
            snprintf(candidate_path, DATA_PATH_LEN, "%s/%.*s", my_ctx->parent_dir, namelen, name);
        }
        // As soon as we met the base.apk, we can stop
        return FILLDIR_ACTOR_STOP;
    }

    return FILLDIR_ACTOR_CONTINUE;
}

static void search_manager(const char *path, int depth, struct list_head *uid_data,
                           struct manager_cache_entry *verified, size_t *verified_count)
{
    int i;
    struct list_head data_path_list;
    INIT_LIST_HEAD(&data_path_list);
    unsigned long data_app_magic = 0;

    // First depth
    struct data_path data;
    strscpy(data.dirpath, path, DATA_PATH_LEN);
    data.depth = depth;
    list_add_tail(&data.list, &data_path_list);

    // we put the apk path we collected here
    char candidate_path[DATA_PATH_LEN];
    candidate_path[0] = 0;

    *verified_count = 0;

    for (i = depth; i >= 0; i--) {
        struct data_path *pos, *n;

        list_for_each_entry_safe (pos, n, &data_path_list, list) {
            candidate_path[0] = 0;
            struct my_dir_context ctx = { .ctx.actor = my_actor,
                                          .data_path_list = &data_path_list,
                                          .parent_dir = pos->dirpath,
                                          .private_data = candidate_path,
                                          .depth = pos->depth };
            struct file *file = ksu_filp_open_nonotify(pos->dirpath, O_RDONLY | O_NOFOLLOW | O_NOATIME | O_DIRECTORY);
            if (IS_ERR(file)) {
                pr_err("Failed to open directory: %s, err: %ld\n", pos->dirpath, PTR_ERR(file));
                goto skip_iterate;
            }

            // grab magic on first folder, which is /data/app
            if (!data_app_magic) {
                if (file->f_inode->i_sb->s_magic) {
                    data_app_magic = file->f_inode->i_sb->s_magic;
                    pr_info("%s: dir: %s got magic! 0x%lx\n", __func__, pos->dirpath, data_app_magic);
                } else {
                    filp_close(file, NULL);
                    goto skip_iterate;
                }
            }

            if (file->f_inode->i_sb->s_magic != data_app_magic) {
                pr_info("%s: skip: %s magic: 0x%lx expected: 0x%lx\n", __func__, pos->dirpath,
                        file->f_inode->i_sb->s_magic, data_app_magic);
                filp_close(file, NULL);
                goto skip_iterate;
            }

            iterate_dir(file, &ctx.ctx);
            filp_close(file, NULL);

            if (!candidate_path[0])
                goto skip_iterate;

            bool is_manager = is_manager_apk(candidate_path);
            pr_info("Found manager base.apk at path: %s, is_manager: %d\n", candidate_path, is_manager);

            // Only record and crown if v2 APK signature verification passes
            if (unlikely(!is_manager))
                goto skip_iterate;

            record_verified_manager(pos->dirpath, candidate_path, uid_data, verified, verified_count);

        skip_iterate:
            list_del(&pos->list);
            if (pos != &data)
                kfree(pos);
        }
    }
}

static bool is_uid_exist(uid_t uid, char *package, void *data)
{
    struct list_head *list = (struct list_head *)data;
    struct uid_data *np;

    bool exist = false;
    list_for_each_entry (np, list, list) {
        if (np->uid == uid % PER_USER_RANGE && strncmp(np->package, package, KSU_MAX_PACKAGE_NAME) == 0) {
            exist = true;
            break;
        }
    }
    return exist;
}

void track_throne(bool prune_only)
{
    mutex_lock(&throne_tracker_mutex);
    const struct cred *old_cred = override_creds(ksu_cred);
    struct file *fp = filp_open(SYSTEM_PACKAGES_LIST_PATH, O_RDONLY, 0);
    if (IS_ERR(fp)) {
        pr_err("%s: open " SYSTEM_PACKAGES_LIST_PATH " failed: %ld\n", __func__, PTR_ERR(fp));
        goto out_revert_cred;
    }

    struct list_head uid_list;
    INIT_LIST_HEAD(&uid_list);

    char chr = 0;
    loff_t pos = 0;
    loff_t line_start = 0;
    char buf[KSU_MAX_PACKAGE_NAME];
    for (;;) {
        ssize_t count = kernel_read(fp, &chr, sizeof(chr), &pos);
        if (count != sizeof(chr))
            break;
        if (chr != '\n')
            continue;

        count = kernel_read(fp, buf, sizeof(buf) - 1, &line_start);
        if (count <= 0) {
            break;
        }
        buf[count] = '\0';

        struct uid_data *data = kzalloc(sizeof(struct uid_data), GFP_KERNEL);
        if (!data) {
            filp_close(fp, 0);
            goto out;
        }

        char *tmp = buf;
        const char *delim = " ";
        char *package = strsep(&tmp, delim);
        char *uid = strsep(&tmp, delim);
        if (!uid || !package) {
            kfree(data);
            pr_err("update_uid: package or uid is NULL!\n");
            break;
        }

        u32 res;
        if (kstrtou32(uid, 10, &res)) {
            kfree(data);
            pr_err("update_uid: uid parse err\n");
            break;
        }
        data->uid = res;
        strscpy(data->package, package, sizeof(data->package));
        list_add_tail(&data->list, &uid_list);
        // reset line start
        line_start = pos;
    }
    filp_close(fp, 0);

    // now update uid list
    struct uid_data *np;
    struct uid_data *n;

    if (prune_only)
        goto prune;

    // collect all installed packages matching the allowed manager package list
    size_t cur_count = 0;
    bool cur_truncated = false;
    list_for_each_entry (np, &uid_list, list) {
        if (!is_manager_package(np->package))
            continue;
        if (cur_count >= KSU_MAX_MANAGER_APPIDS) {
            cur_truncated = true;
            break;
        }
        cur_candidates[cur_count].uid = np->uid % KSU_PER_USER_RANGE;
        strscpy(cur_candidates[cur_count].package, np->package, KSU_MAX_PACKAGE_NAME);
        cur_count++;
    }

    if (cur_count == 0) {
        verified_manager_count = 0;
        last_candidate_count = 0;
        last_candidates_truncated = false;
        if (ksu_is_manager_appid_valid()) {
            pr_info("manager is uninstalled, invalidate it!\n");
            ksu_invalidate_manager_uid();
        }
        goto prune;
    }

    bool candidates_same = !cur_truncated && !last_candidates_truncated && cur_count == last_candidate_count;
    size_t i, j;
    if (candidates_same) {
        for (i = 0; i < cur_count; i++) {
            bool matched = false;
            for (j = 0; j < last_candidate_count; j++) {
                if (cur_candidates[i].uid == last_candidates[j].uid &&
                    strncmp(cur_candidates[i].package, last_candidates[j].package, KSU_MAX_PACKAGE_NAME) == 0) {
                    matched = true;
                    break;
                }
            }
            if (!matched) {
                candidates_same = false;
                break;
            }
        }
    }

    bool need_rescan = !candidates_same;
    if (!need_rescan) {
        // verify every cached verified manager APK still exists on disk
        for (i = 0; i < verified_manager_count; i++) {
            struct path p;
            int ret = kern_path(verified_managers[i].apk_path, 0, &p);
            if (ret == 0) {
                path_put(&p);
            } else {
                if (ret != -ENOENT)
                    pr_err("stat cached manager path failed: %d (path=%s)\n", ret, verified_managers[i].apk_path);
                need_rescan = true;
                break;
            }
        }
    }

    if (!need_rescan) {
        pr_info("manager candidates and verified apk paths unchanged, skip search!\n");
        goto prune;
    }

    size_t scan_count = 0;
    pr_info("Searching managers (default " KSU_PACKAGE_NAME ")...\n");
    search_manager("/data/app", 2, &uid_list, scan_verified, &scan_count);
    pr_info("Search manager finished: %zu verified\n", scan_count);

    verified_manager_count = scan_count;
    for (i = 0; i < scan_count; i++)
        verified_managers[i] = scan_verified[i];

    last_candidate_count = cur_count;
    last_candidates_truncated = cur_truncated;
    for (i = 0; i < cur_count; i++)
        last_candidates[i] = cur_candidates[i];

    uid_t found_appids[KSU_MAX_MANAGER_APPIDS];
    for (i = 0; i < scan_count; i++) {
        found_appids[i] = scan_verified[i].uid;
        pr_info("Crowning manager: uid=%u pkg=%s\n", scan_verified[i].uid, scan_verified[i].package);
    }
    ksu_set_manager_appids(found_appids, scan_count);

prune:
    // then prune the allowlist
    ksu_prune_allowlist(is_uid_exist, &uid_list);
out:
    // free uid_list
    list_for_each_entry_safe (np, n, &uid_list, list) {
        list_del(&np->list);
        kfree(np);
    }
out_revert_cred:
    revert_creds(old_cred);
    mutex_unlock(&throne_tracker_mutex);
}

void __init ksu_throne_tracker_init()
{
    // nothing to do
}

void __exit ksu_throne_tracker_exit()
{
    // nothing to do
}
