package com.padpilot.ui.tester

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.padpilot.controllers.ControllerProfile

/**
 * Product photos live in assets/controllers/<profile id>.{webp,png,jpg}
 * (add them with tools/fetch_controller_images.py, or drop in your own). Credits for
 * them go in assets/controllers/CREDITS.txt and are shown in Power tools.
 * A profile without a photo falls back to its drawing.
 */
object ControllerImages {
    private val cache = HashMap<String, ImageBitmap?>()

    fun load(context: Context, id: String): ImageBitmap? = synchronized(cache) {
        cache.getOrPut(id) {
            listOf("webp", "png", "jpg", "jpeg").firstNotNullOfOrNull { ext ->
                try {
                    context.assets.open("controllers/$id.$ext").use { s ->
                        BitmapFactory.decodeStream(s)?.asImageBitmap()
                    }
                } catch (_: Exception) { null }
            }
        }
    }

    fun credits(context: Context): List<String> = try {
        context.assets.open("controllers/CREDITS.txt").bufferedReader().readLines().filter { it.isNotBlank() && !it.startsWith("#") }
    } catch (_: Exception) { emptyList() }
}

@Composable
fun ControllerPicture(profile: ControllerProfile, modifier: Modifier = Modifier, variantId: String? = null) {
    val context = LocalContext.current
    // Photos are per controller, not per variant, so a variant always shows its drawing.
    val img = remember(profile.id, variantId) { if (variantId == null) ControllerImages.load(context, profile.id) else null }
    if (img != null) {
        Image(img, contentDescription = profile.displayName, modifier = modifier.aspectRatio(ControllerDrawings.ASPECT_RATIO), contentScale = ContentScale.Fit)
    } else {
        ControllerArt(profile, modifier, variantId = variantId)
    }
}
