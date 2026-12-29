package com.hereliesaz.stencilartist.app

import com.hereliesaz.stencilartist.core.DepthLighting
import com.hereliesaz.stencilartist.core.RgbaImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * One on-demand Depth Anything model session shared by background masking and source relighting.
 * The model is never fetched merely to open the app; the state requests it only when needed.
 */
class DepthEstimator(loader: ModelLoader) {
    private val lock = Mutex()
    private val model = SharedModel(loader, DepthLighting.MODEL_FILE)

    suspend fun estimate(image: RgbaImage, edge: Int = DepthLighting.INPUT_EDGE): FloatArray = lock.withLock {
        val net = model.get()
        val input = withContext(Dispatchers.Default) { DepthLighting.input(image, edge) }
        val prediction = net.run(input.values, input.shape)
        withContext(Dispatchers.Default) {
            DepthLighting.depth(prediction, input, image.width, image.height)
        }
    }
}
