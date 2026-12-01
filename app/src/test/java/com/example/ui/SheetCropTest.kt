package com.example.ui

import android.graphics.BitmapFactory
import android.graphics.Color
import com.example.domain.AppConfig
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SheetCropTest {

    @Test
    fun testSheetCropBoundsAndColors() {
        val file = File("src/main/res/drawable-nodpi/social_icons_sheet.jpeg").let {
            if (it.exists()) it else File("app/src/main/res/drawable-nodpi/social_icons_sheet.jpeg")
        }
        val bitmap = BitmapFactory.decodeFile(file.absolutePath)
        assertTrue("Bitmap should be decoded", bitmap != null && bitmap.width > 0 && bitmap.height > 0)

        for (group in AppConfig.AppGroup.values()) {
            val crop = SheetCrop.getCropForGroup(group)

            // Crop rectangle lies fully inside the image
            assertTrue("${group.name} x within bounds", crop.x >= 0)
            assertTrue("${group.name} y within bounds", crop.y >= 0)
            assertTrue("${group.name} right within bounds", crop.x + crop.side <= bitmap.width)
            assertTrue("${group.name} bottom within bounds", crop.y + crop.side <= bitmap.height)
            assertTrue("${group.name} side > 0", crop.side > 0)

            // Center pixel (or representative interior pixel for Facebook whose 'f' is white) is non-white
            val interiorX = if (group == AppConfig.AppGroup.FACEBOOK) crop.x + 8 else crop.x + crop.side / 2
            val interiorPixel = bitmap.getPixel(interiorX, crop.y + crop.side / 2)
            val interiorSum = Color.red(interiorPixel) + Color.green(interiorPixel) + Color.blue(interiorPixel)
            assertTrue("${group.name} interior pixel is non-white", interiorSum < 3 * 235)

            // Pixel 2px outside the crop on the left is white or very light
            val outsideLeftX = crop.x - 2
            assertTrue("${group.name} outside left x >= 0", outsideLeftX >= 0)
            val outsidePixel = bitmap.getPixel(outsideLeftX, crop.y + crop.side / 2)
            val outsideSum = Color.red(outsidePixel) + Color.green(outsidePixel) + Color.blue(outsidePixel)
            assertTrue("${group.name} outside left pixel is white or very light", outsideSum >= 650)
        }
    }
}
