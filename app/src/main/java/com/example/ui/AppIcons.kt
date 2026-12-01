package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AppConfig
import kotlin.math.roundToInt

/**
 * Measured from social_icons_sheet.jpeg (665x300 px), Row 1:
 * Scanned non-white pixel bounding boxes:
 * - Facebook:  bbox=(19, 20, 52x52), center=(44.5, 45.5), side=52, square=(19, 20, 52x52)
 * - TikTok:    bbox=(163, 20, 52x52), center=(188.5, 45.5), side=52, square=(163, 20, 52x52)
 * - Instagram: bbox=(379, 20, 52x52), center=(404.5, 45.5), side=52, square=(379, 20, 52x52)
 * - YouTube:   bbox=(451, 20, 52x52), center=(476.5, 45.5), side=52, square=(451, 20, 52x52)
 *
 * Inset each square by 1 px on every side (x + 1, y + 1, side - 2):
 * - Facebook:  x = 20,  y = 21, side = 50
 * - TikTok:    x = 164, y = 21, side = 50
 * - Instagram: x = 380, y = 21, side = 50
 * - YouTube:   x = 452, y = 21, side = 50
 */
object SheetCrop {
    data class CropRect(val x: Int, val y: Int, val side: Int) {
        val width: Int get() = side
        val height: Int get() = side
    }

    val facebook = CropRect(x = 20, y = 21, side = 50)
    val tiktok = CropRect(x = 164, y = 21, side = 50)
    val instagram = CropRect(x = 380, y = 21, side = 50)
    val youtube = CropRect(x = 452, y = 21, side = 50)

    fun getCropForGroup(group: AppConfig.AppGroup): CropRect {
        return when (group) {
            AppConfig.AppGroup.FACEBOOK -> facebook
            AppConfig.AppGroup.TIKTOK -> tiktok
            AppConfig.AppGroup.INSTAGRAM -> instagram
            AppConfig.AppGroup.YOUTUBE -> youtube
        }
    }
}

@Composable
fun AppGroupIcon(
    group: AppConfig.AppGroup,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
) {
    val bitmap = ImageBitmap.imageResource(R.drawable.social_icons_sheet)
    val crop = remember(group) { SheetCrop.getCropForGroup(group) }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(22.dp * (size / 36.dp))),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val dstPx = size.toPx().roundToInt()
            drawImage(
                image = bitmap,
                srcOffset = IntOffset(crop.x, crop.y),
                srcSize = IntSize(crop.side, crop.side),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(dstPx, dstPx),
                filterQuality = FilterQuality.High,
            )
        }
    }
}
