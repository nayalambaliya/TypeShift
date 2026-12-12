package com.nayal.aikeyboard.design

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.IntOffset
import com.nayal.aikeyboard.generated.Tokens

/** Token spring → Compose spec. With "Remove animations" on, a short fade-length tween instead. */
@Composable
fun <T> lensSpring(spec: SpringSpec = Tokens.Motion.smooth): FiniteAnimationSpec<T> =
    if (Lens.reduceMotion) tween(Tokens.Motion.reducedMotionMillis) else spring(dampingRatio = spec.damping, stiffness = spec.stiffness)

fun <T> springOf(spec: SpringSpec): FiniteAnimationSpec<T> = spring(dampingRatio = spec.damping, stiffness = spec.stiffness)

/** Glass materializes by scaling up from slightly smaller while fading in — never a hard pop. */
@Composable
fun materializeIn(): EnterTransition =
    if (Lens.reduceMotion) fadeIn(tween(Tokens.Motion.reducedMotionMillis))
    else fadeIn(springOf(Tokens.Motion.smooth)) + scaleIn(springOf(Tokens.Motion.lively), initialScale = 0.92f)

@Composable
fun materializeOut(): ExitTransition =
    if (Lens.reduceMotion) fadeOut(tween(Tokens.Motion.reducedMotionMillis))
    else fadeOut(tween(Tokens.Motion.fastMillis)) + scaleOut(tween(Tokens.Motion.fastMillis), targetScale = 0.96f)

val offsetSpring = spring<IntOffset>(dampingRatio = Tokens.Motion.smooth.damping, stiffness = Tokens.Motion.smooth.stiffness)
