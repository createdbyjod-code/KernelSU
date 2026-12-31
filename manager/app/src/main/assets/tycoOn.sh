#!/system/bin/sh
#==============================================
#   T Y C O O N   R O O T   P U R G E
#   by TyCoOn
#==============================================
[ "$(id -u)" != "0" ] && exec su -c "sh $0"

C='\033[1;36m'; G='\033[1;32m'; Y='\033[1;33m'; N='\033[0m'
p(){ printf "${C}▸${N} %s\n" "$*"; }
ok(){ printf "  ${G}✓${N} %s\n" "$*"; }

printf "${C}TYCOON ROOT PURGE${N} · uid $(id -u)\n"

p "uninstall"
pm uninstall com.audit.appinspector
ok "done"

p "storage sweep"
find /sdcard/ /storage/emulated/0/ \( -iname "*audit*" -o -iname "*inspector*" -o -iname "*toxy*" \) -exec rm -rf {} + 2>/dev/null
ok "done"

p "usage stats"
rm -rf /data/system/usagestats/* /data/system_ce/0/usagestats/* /data/system_de/0/usagestats/*
ok "wiped"

p "batterystats + appops"
rm -rf /data/system/batterystats.bin /data/system/appops.xml
ok "wiped"

p "app data"
rm -rf /data/data/com.audit.appinspector /data/user_de/0/com.audit.appinspector
rm -rf /sdcard/Android/media/com.audit.appinspector /sdcard/Android/data/com.audit.appinspector
ok "wiped"

p "identifiers"
settings delete ssaid com.audit.appinspector
settings delete secure android_id
ok "wiped"

printf "\n${Y}TyCoOn purge fucked toxy wanna go high?${N} Enter 💀\n"
read -r _

sync
printf "${Y}restarting zygote…${N}\n"
setprop ctl.restart zygote
