package com.gammac3.ddlapp.ui

import androidx.compose.animation.core.CubicBezierEasing

// 整页水平切换（筛选换档、首页 ↔ 设置）共用同一条时长与缓动：
// 240ms、ease-in-out。两页同时在场、不透明、首尾相接，途中不重影不闪空。
const val SlideMs = 240

val SlideEase = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
