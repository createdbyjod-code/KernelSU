package me.weishu.kernelsu.ui.screen.keygate

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import me.weishu.kernelsu.R
import me.weishu.kernelsu.ui.screen.home.BgmMuteButton
import me.weishu.kernelsu.ui.screen.home.TyColors
import me.weishu.kernelsu.ui.screen.home.TyDevLinksRow
import me.weishu.kernelsu.ui.util.LicenseManager
import me.weishu.kernelsu.ui.util.LicenseResult

@Composable
fun KeyGateScreen(
    initialError: String? = null,
    onActivated: () -> Unit,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()

    val hwid = remember(context) { LicenseManager.getHardwareId(context) }
    var keyInput by remember { mutableStateOf(LicenseManager.getSavedKey(context)) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember(initialError) { mutableStateOf(initialError) }

    fun copyHwid() {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Manager HWID", hwid))
        Toast.makeText(context, "HWID copied: $hwid", Toast.LENGTH_SHORT).show()
    }

    fun submitKey() {
        if (isLoading) return
        val cleaned = keyInput.trim().uppercase()
        if (cleaned.isEmpty()) {
            errorMessage = "Please enter your license key."
            return
        }
        isLoading = true
        errorMessage = null
        scope.launch {
            when (val res = LicenseManager.activate(context, cleaned)) {
                is LicenseResult.Active -> {
                    Toast.makeText(context, "${me.weishu.kernelsu.BuildConfig.MANAGER_DISPLAY_NAME} Activated!", Toast.LENGTH_SHORT).show()
                    onActivated()
                }
                is LicenseResult.Blocked -> {
                    errorMessage = res.message
                }
                is LicenseResult.Error -> {
                    errorMessage = res.message
                }
            }
            isLoading = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
    ) {
        // Floating mute toggle matching Home screen
        BgmMuteButton(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 12.dp, end = 12.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Spacer(Modifier.height(12.dp))

            // Full uncropped ty.png banner card inside the Key Gate
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp)),
                shape = RoundedCornerShape(26.dp),
                color = TyColors.GlassSurfaceStrong,
                border = BorderStroke(
                    width = 1.2.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            TyColors.AccentGlow.copy(alpha = 0.78f),
                            TyColors.AccentRose.copy(alpha = 0.55f),
                        )
                    )
                ),
            ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(225.dp)
                            .background(Color.Black),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ty_working_banner),
                            contentDescription = stringResource(R.string.brand_name),
                            modifier = Modifier
                                .fillMaxSize(),
                            contentScale = ContentScale.Fit,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(32.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, Color(0xE60A0A14))
                                    )
                                )
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xE60A0A14))
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = TyColors.AccentRose,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.brand_name),
                                color = TyColors.TextPrimary,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(
                            text = "One Device · One Key · Hardware Locked",
                            color = TyColors.TextSecondary,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            // HWID & License Input Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = TyColors.GlassSurfaceStrong,
                border = BorderStroke(1.dp, TyColors.GlassBorder),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Hardware ID Display
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xAA05050C),
                        border = BorderStroke(1.dp, TyColors.AccentGlow.copy(alpha = 0.35f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "HARDWARE ID",
                                    color = TyColors.TextMuted,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = hwid,
                                    color = TyColors.AccentSilver,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            IconButton(onClick = ::copyHwid) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy HWID",
                                    tint = TyColors.AccentGlow,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }

                    // License Key Field
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it.uppercase() },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("License Key (TY-XXXX-XXXX-XXXX)") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                tint = TyColors.AccentRose,
                            )
                        },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Characters,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { submitKey() }),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = TyColors.AccentRose,
                            unfocusedBorderColor = TyColors.GlassBorder,
                            focusedTextColor = TyColors.TextPrimary,
                            unfocusedTextColor = TyColors.TextPrimary,
                            focusedLabelColor = TyColors.AccentRose,
                            unfocusedLabelColor = TyColors.TextSecondary,
                            cursorColor = TyColors.AccentGlow,
                            focusedContainerColor = Color(0x8805050C),
                            unfocusedContainerColor = Color(0x8805050C),
                        ),
                    )

                    if (!errorMessage.isNullOrBlank()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = TyColors.AccentRed.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, TyColors.AccentRed.copy(alpha = 0.55f)),
                        ) {
                            Text(
                                text = errorMessage ?: "",
                                color = Color(0xFFFFB3BC),
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            )
                        }
                    }

                    Button(
                        onClick = ::submitKey,
                        enabled = !isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFD93F87),
                            contentColor = Color.White,
                            disabledContainerColor = Color(0x66D93F87),
                        ),
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Activate Device",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            // Dev Web & Dev Telegram links to request a key
            TyDevLinksRow(onOpenUrl = { uriHandler.openUri(it) })

            Spacer(Modifier.height(16.dp))
        }
    }
}
