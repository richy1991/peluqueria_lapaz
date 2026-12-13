package com.legendclub.barberia.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import com.legendclub.barberia.ui.icons.filled.Visibility
import com.legendclub.barberia.ui.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.delay
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import com.legendclub.barberia.R
import com.legendclub.barberia.ui.theme.LocalClubColors
import kotlinx.coroutines.delay

val LocalClubNavBarHidden = compositionLocalOf { false }
internal val LocalClubGlassDepth = compositionLocalOf { 0 }
const val ClubBrandSubtitle = "BARBER-SHOP"

@Composable
fun clubGlassContainerColor(color: Color, alpha: Float = color.alpha): Color =
    if (LocalClubGlassDepth.current > 0) Color.Transparent else color.copy(alpha = alpha.coerceIn(0f, 1f))

@Composable
fun clubGlassContainerBorder(border: BorderStroke): BorderStroke? =
    if (LocalClubGlassDepth.current > 0) null else border

class ClubCardCascadeController {
    private var nextCardIndex = 0

    private val staggerDelays = intArrayOf(0, 85, 155, 215, 265, 305)

    fun nextDelayMillis(): Int {
        val index = nextCardIndex++
        return staggerDelays[index.coerceAtMost(staggerDelays.lastIndex)]
    }
}

val LocalClubCardCascadeController = compositionLocalOf<ClubCardCascadeController?> { null }

private data class ClubPageHeaderData(val eyebrow: String = "", val title: String = "", val description: String = "")
private class ClubPageHeaderController(val expandedHeight: androidx.compose.ui.unit.Dp, val update: (ClubPageHeaderData) -> Unit)
private val LocalClubPageHeaderController = compositionLocalOf<ClubPageHeaderController?> { null }

@Composable
fun ClubBackdrop(
    floatingPageHeader: Boolean = false,
    content: @Composable () -> Unit,
) {
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val statusBarInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val expandedHeaderHeight = maxOf(configuration.screenWidthDp.dp / 1.5f, statusBarInset + 214.dp)
    val collapsedHeaderHeight = statusBarInset + 84.dp
    val collapseDistancePx = with(density) { 160.dp.toPx() }
    val headerData = remember { mutableStateOf(ClubPageHeaderData()) }
    val headerController = remember(expandedHeaderHeight) {
        ClubPageHeaderController(expandedHeaderHeight) { headerData.value = it }
    }
    var headerScrollPx by rememberSaveable(floatingPageHeader) { mutableFloatStateOf(0f) }
    val headerProgress = if (floatingPageHeader) (headerScrollPx / collapseDistancePx).coerceIn(0f, 1f) else 0f
    val visibleHeaderHeight = lerp(expandedHeaderHeight.value, collapsedHeaderHeight.value, headerProgress).dp
    var navBarHidden by remember { mutableStateOf(false) }
    val accumulatedScroll = remember { floatArrayOf(0f) }
    val scrollConnection = remember(floatingPageHeader, collapseDistancePx) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val delta = consumed.y
                if (floatingPageHeader && delta != 0f) {
                    headerScrollPx = (headerScrollPx - delta).coerceIn(0f, collapseDistancePx)
                }
                if (delta < 0f) {
                    accumulatedScroll[0] -= delta
                    if (accumulatedScroll[0] > 28f) {
                        navBarHidden = true
                        accumulatedScroll[0] = 0f
                    }
                } else if (delta > 0f) {
                    accumulatedScroll[0] -= delta
                    if (accumulatedScroll[0] < -18f) {
                        navBarHidden = false
                        accumulatedScroll[0] = 0f
                    }
                }
                return Offset.Zero
            }
        }
    }
    Box(Modifier.fillMaxSize().nestedScroll(scrollConnection)) {
        CompositionLocalProvider(
            LocalClubNavBarHidden provides navBarHidden,
            LocalClubPageHeaderController provides if (floatingPageHeader) headerController else null,
        ) {
            val contentInsets = if (floatingPageHeader) {
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            } else {
                Modifier.fillMaxSize().safeDrawingPadding()
            }
            Box(contentInsets) {
                content()
            }
        }
        if (floatingPageHeader) {
            FloatingClubPageHeader(
                data = headerData.value,
                expandedHeight = expandedHeaderHeight,
                visibleHeight = visibleHeaderHeight,
                progress = headerProgress,
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().zIndex(2f),
            )
        }
    }
}

@Composable
private fun FloatingClubPageHeader(
    data: ClubPageHeaderData,
    expandedHeight: androidx.compose.ui.unit.Dp,
    visibleHeight: androidx.compose.ui.unit.Dp,
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val logoSize = lerp(42f, 31f, progress).dp
    val titleSize = lerp(31f, 17f, progress).sp
    val titleLineHeight = lerp(37f, 21f, progress).sp
    val descriptionHeight = lerp(40f, 0f, progress).dp
    val headerShape = RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp)
    Box(
        modifier
            .fillMaxWidth()
            .height(visibleHeight)
            .clip(headerShape)
            .border(BorderStroke(0.8.dp, Color.White.copy(alpha = 0.34f)), headerShape),
    ) {
        Box(Modifier.fillMaxSize().background(Color(0xE60B0D10)))
        Image(
            painter = painterResource(R.drawable.salon_header),
            contentDescription = null,
            modifier = Modifier.fillMaxWidth().height(expandedHeight),
            contentScale = ContentScale.Crop,
            alpha = 0.20f,
        )
        Box(
            Modifier.fillMaxSize().drawBehind {
                drawRect(
                    Brush.radialGradient(
                        colorStops = arrayOf(
                            0f to Color(0xFFD9E1EB).copy(alpha = 0.18f),
                            1f to Color.Transparent,
                        ),
                        center = Offset(size.width * 0.94f, size.height * 0.08f),
                        radius = size.width * 1.05f,
                    ),
                )
            },
        )
        val headerText = Color(0xFFF3F4F6)
        val headerMuted = Color(0xFFC2C7CE)
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = 18.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BrandMark(size = logoSize.value.toInt())
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("LEGEND CLUB", color = headerText, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.1.sp)
                    Text(
                        ClubBrandSubtitle,
                        color = headerMuted,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Column(Modifier.fillMaxWidth().clipToBounds().padding(bottom = 14.dp)) {
                if (data.eyebrow.isNotBlank() && progress < 0.96f) {
                    Text(
                        data.eyebrow.uppercase(),
                        color = headerMuted,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.5.sp,
                        maxLines = 1,
                    )
                }
                TypewriterHeaderTitle(
                    text = data.title,
                    color = headerText,
                    fontSize = titleSize,
                    lineHeight = titleLineHeight,
                    maxLines = if (progress < 0.45f) 2 else 1,
                )
                if (data.description.isNotBlank() && progress < 0.96f) {
                    Box(Modifier.fillMaxWidth().height(descriptionHeight).clipToBounds()) {
                        Text(
                            data.description,
                            color = headerMuted,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TypewriterHeaderTitle(
    text: String,
    color: Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    lineHeight: androidx.compose.ui.unit.TextUnit,
    maxLines: Int,
) {
    var visibleCharacters by remember(text) { mutableIntStateOf(0) }
    LaunchedEffect(text) {
        for (index in 1..text.length) {
            visibleCharacters = index
            delay(12)
        }
    }
    Text(
        text = text.take(visibleCharacters),
        color = color,
        fontSize = fontSize,
        lineHeight = lineHeight,
        fontWeight = FontWeight.Black,
        maxLines = maxLines,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
    )
}

@Composable
fun BrandMark(modifier: Modifier = Modifier, size: Int = 54) {
    Image(
        painter = painterResource(R.drawable.legend_club_bear_mark),
        contentDescription = "Emblema de LEGEND CLUB",
        contentScale = ContentScale.Crop,
        modifier = modifier.size(size.dp).clip(RoundedCornerShape(16.dp)),
    )
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    enteringDelayMillis: Int? = null,
    contentPadding: Dp = 18.dp,
    content: @Composable () -> Unit,
) {
    val colors = LocalClubColors.current
    val glassDepth = LocalClubGlassDepth.current
    val nested = glassDepth > 0
    val cascadeController = LocalClubCardCascadeController.current
    val automaticDelay = remember(cascadeController, nested) {
        if (nested) 0 else cascadeController?.nextDelayMillis() ?: 0
    }
    val delayMillis = enteringDelayMillis ?: automaticDelay
    val shape = RoundedCornerShape(15.dp)
    val visible = remember(cascadeController) { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = visible,
        modifier = modifier.fillMaxWidth(),
        enter = if (nested) androidx.compose.animation.EnterTransition.None else
            fadeIn(initialAlpha = 0.76f, animationSpec = tween(420, delayMillis, FastOutSlowInEasing)) +
                slideInVertically(tween(420, delayMillis, FastOutSlowInEasing)) { -it / 32 },
        exit = fadeOut(tween(90)),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = shape,
            color = clubGlassContainerColor(colors.glassSurface),
            contentColor = colors.text,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            border = if (!nested) BorderStroke(1.dp, colors.glassBorder) else null,
        ) {
            CompositionLocalProvider(LocalClubGlassDepth provides glassDepth + 1) {
                Column(
                    Modifier.padding(contentPadding),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) { content() }
            }
        }
    }
}

@Composable
fun ClubCascadeItem(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val cascadeController = LocalClubCardCascadeController.current
    val nested = LocalClubGlassDepth.current > 0
    val delayMillis = remember(cascadeController, nested) {
        if (nested) 0 else cascadeController?.nextDelayMillis() ?: 0
    }
    val visible = remember(cascadeController) { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = visible,
        modifier = modifier,
        enter = if (nested) androidx.compose.animation.EnterTransition.None else
            fadeIn(initialAlpha = 0.76f, animationSpec = tween(420, delayMillis, FastOutSlowInEasing)) +
                slideInVertically(tween(420, delayMillis, FastOutSlowInEasing)) { it / 32 },
        exit = fadeOut(tween(90)),
    ) { content() }
}

@Composable
fun ClubButton(
    text: String,
    modifier: Modifier = Modifier,
    secondary: Boolean = false,
    enabled: Boolean = true,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = LocalClubColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && enabled && !loading) 0.98f else 1f,
        animationSpec = tween(durationMillis = if (pressed) 135 else 95, easing = FastOutSlowInEasing),
        label = "club-button-press",
    )
    val buttonShape = RoundedCornerShape(15.dp)
    val buttonFace = when {
        secondary -> colors.raised
        !enabled || loading -> colors.raised
        else -> colors.accent
    }
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.fillMaxWidth().heightIn(min = 50.dp).graphicsLayer {
            scaleX = pressScale
            scaleY = pressScale
        },
        interactionSource = interactionSource,
        shape = buttonShape,
        border = if (secondary) BorderStroke(1.dp, colors.border) else null,
        colors = ButtonDefaults.buttonColors(
            containerColor = buttonFace,
            contentColor = if (secondary) colors.text else colors.accentForeground,
            disabledContainerColor = colors.raised,
            disabledContentColor = colors.muted,
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            focusedElevation = 0.dp,
            hoveredElevation = 0.dp,
            disabledElevation = 0.dp,
        ),
    ) {
        if (loading) {
            CircularProgressIndicator(
                Modifier.size(19.dp),
                color = if (secondary) colors.text else colors.accentForeground,
                strokeWidth = 2.dp,
            )
        } else {
            Text(text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
}

@Composable
fun ClubTactileSurface(
    selected: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = LocalClubColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.98f else 1f,
        animationSpec = tween(durationMillis = if (pressed) 135 else 95, easing = FastOutSlowInEasing),
        label = "club-surface-press",
    )
    val shape = RoundedCornerShape(15.dp)
    val edge = if (selected) colors.accent else colors.border
    val face = if (selected) colors.accentSoft else colors.raised
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.graphicsLayer {
            scaleX = pressScale
            scaleY = pressScale
        },
        interactionSource = interactionSource,
        shape = shape,
        color = face,
        contentColor = colors.text,
        border = BorderStroke(1.dp, edge),
        shadowElevation = 0.dp,
    ) {
        Box(Modifier.fillMaxWidth()) { content() }
    }
}

@Composable
fun ClubTextField(
    label: String? = null,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    isPassword: Boolean = false,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
) {
    val colors = LocalClubColors.current
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = label?.let { { Text(it) } },
        placeholder = { if (placeholder.isNotEmpty()) Text(placeholder) },
        singleLine = singleLine,
        maxLines = maxLines,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = if (isPassword && !passwordVisible) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = if (isPassword) {
            {
                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                    Icon(
                        imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = if (passwordVisible) "Ocultar contraseña" else "Mostrar contraseña",
                        tint = colors.muted,
                    )
                }
            }
        } else null,
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = colors.text,
            unfocusedTextColor = colors.text,
            focusedBorderColor = colors.accent,
            unfocusedBorderColor = colors.glassBorder,
            focusedLabelColor = colors.accent,
            unfocusedLabelColor = colors.muted,
            cursorColor = colors.accent,
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
        ),
    )
}
@Composable
fun InlineNotice(
    text: String,
    success: Boolean = false,
    glass: Boolean = false,
    dismissAfterMillis: Long? = if (success) null else 5_000,
    onDismiss: (() -> Unit)? = null,
) {
    var visible by rememberSaveable(text, success) { mutableStateOf(text.isNotBlank()) }
    LaunchedEffect(text, success) {
        visible = text.isNotBlank()
        if (visible && dismissAfterMillis != null) {
            delay(dismissAfterMillis)
            visible = false
            onDismiss?.invoke()
        }
    }
    val colors = LocalClubColors.current
    val tone = if (success) colors.success else colors.danger
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(130, easing = FastOutSlowInEasing)) +
            slideInVertically(tween(130, easing = FastOutSlowInEasing)) { -it / 8 },
        exit = fadeOut(tween(180, easing = FastOutSlowInEasing)) +
            slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { -it / 5 },
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(13.dp),
            color = if (glass) tone.copy(alpha = 0.12f) else colors.raised,
            border = BorderStroke(1.dp, tone.copy(alpha = 0.35f)),
        ) {
            Text(text, color = tone, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(13.dp))
        }
    }
}

@Composable
fun PageHeading(eyebrow: String? = null, title: String, description: String? = null) {
    val colors = LocalClubColors.current
    val floatingController = LocalClubPageHeaderController.current
    if (floatingController != null) {
        SideEffect {
            floatingController.update(ClubPageHeaderData(eyebrow.orEmpty(), title, description.orEmpty()))
        }
        Spacer(Modifier.height(floatingController.expandedHeight))
    } else {
        ClubCascadeItem {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (eyebrow != null) Text(eyebrow.uppercase(), color = colors.accent, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                Text(title, color = colors.text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
                if (description != null) Text(description, color = colors.muted, fontSize = 13.sp, lineHeight = 20.sp)
            }
        }
    }
}

@Composable
fun AppBackButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = LocalClubColors.current.accent)
    }
}
