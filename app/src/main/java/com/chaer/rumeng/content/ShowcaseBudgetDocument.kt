package com.chaer.rumeng.content

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshModel
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector2
import com.pico.spatial.core.math.Vector3

private const val BUDGET_PAGE_WIDTH = .170f
private const val BUDGET_PAGE_DEPTH = .115f

internal class ShowcaseBudgetDocument(
    val entity: Entity,
    private val page: Entity,
    private val hinge: TransformComponent,
    private val issued: Entity,
    private val returned: Entity,
) {
    fun setOpenFraction(fraction: Float) {
        val progress = fraction.coerceIn(0f, 1f)
        // The near edge stays over the folder while the far edge rises into view.
        hinge.setPosition(Vector3(0f, .010f + .014f * progress, .054f))
        hinge.setEulerAngles(EulerAngles(68f * progress, 0f, 0f))
        page.enabled = progress > 0f
    }

    fun showReceipt(side: ShowcaseSide) {
        issued.enabled = side == ShowcaseSide.Left
        returned.enabled = side == ShowcaseSide.Right
    }
}

internal fun createShowcaseBudgetDocument(): ShowcaseBudgetDocument {
    val root = Entity()
    try {
        val page = root.budgetChild()
        val pageCenter = -BUDGET_PAGE_DEPTH / 2f
        val paper = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color4(.90f, .86f, .76f, 1f))
        }
        page.budgetChild(Vector3(0f, 0f, pageCenter)).components.set(
            ModelComponent(MeshResource.createBox(Vector3(BUDGET_PAGE_WIDTH, .002f, BUDGET_PAGE_DEPTH), .0006f), paper),
        )
        page.budgetChild(Vector3(0f, .0013f, pageCenter)).setBudgetPrint(
            budgetPageBitmap(), BUDGET_PAGE_WIDTH, BUDGET_PAGE_DEPTH,
        )

        val badgeCenter = Vector3(.053f, .0016f, -.012f)
        val issued = page.budgetChild(badgeCenter).apply {
            setBudgetPrint(budgetReceiptBitmap("已签发", Color.rgb(21, 99, 73)), .049f, .017f)
            enabled = false
        }
        val returned = page.budgetChild(badgeCenter).apply {
            setBudgetPrint(budgetReceiptBitmap("已退回", Color.rgb(132, 68, 18)), .049f, .017f)
            enabled = false
        }
        val hinge = checkNotNull(page.components[TransformComponent::class.java])
        return ShowcaseBudgetDocument(root, page, hinge, issued, returned).apply { setOpenFraction(0f) }
    } catch (failure: Exception) {
        runCatching { root.destroy(true) }
        throw failure
    }
}

private fun Entity.budgetChild(position: Vector3 = Vector3(0f, 0f, 0f)): Entity {
    val child = Entity()
    if (!addChild(child)) {
        child.destroy(true)
        error("Could not attach a budget document component")
    }
    checkNotNull(child.components[TransformComponent::class.java]).setPosition(position)
    return child
}

private fun Entity.setBudgetPrint(bitmap: Bitmap, width: Float, depth: Float) {
    val x = width / 2f
    val z = depth / 2f
    val corners = listOf(Vector3(-x, 0f, -z), Vector3(x, 0f, -z), Vector3(-x, 0f, z), Vector3(x, 0f, z))
    val coordinates = listOf(Vector2(0f, 1f), Vector2(1f, 1f), Vector2(0f, 0f), Vector2(1f, 0f))
    val mesh = MeshResource.createSphere(.01f).also {
        check(it.replaceWithMeshModel(MeshModel(corners, listOf(0, 2, 1, 1, 2, 3), uv0 = coordinates)))
    }
    val print = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
        setCullingMode(MaterialCullingMode.NONE)
        setBaseColorTexture(TextureResource.create(bitmap))
        setBaseColor(Color4(1f, 1f, 1f, 1f))
    }
    components.set(ModelComponent(mesh, print))
}

private fun budgetPageBitmap(): Bitmap {
    val bitmap = Bitmap.createBitmap(1024, 692, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val ink = Color.rgb(22, 36, 51)
    val secondary = Color.rgb(60, 75, 88)
    val divider = Color.rgb(186, 182, 167)
    val emphasis = Color.rgb(130, 61, 23)
    val bold = Typeface.create("sans-serif", Typeface.BOLD)
    canvas.drawColor(Color.rgb(250, 247, 236))

    fun text(value: String, x: Float, baseline: Float, size: Float, color: Int, weight: Typeface) {
        paint.color = color
        paint.textSize = size
        paint.typeface = weight
        canvas.drawText(value, x, baseline, paint)
    }

    paint.color = Color.rgb(130, 100, 53)
    canvas.drawRect(51f, 57f, 65f, 141f, paint)
    text("项目预算审批", 88f, 132f, 91f, ink, bold)
    paint.color = divider
    canvas.drawRect(51f, 178f, 973f, 182f, paint)
    canvas.drawRect(502f, 226f, 506f, 374f, paint)
    text("原方案", 60f, 268f, 50f, secondary, Typeface.DEFAULT)
    text("本次申请", 553f, 268f, 50f, secondary, Typeface.DEFAULT)
    text("10 万元", 60f, 366f, 85f, ink, bold)
    text("12 万元", 553f, 366f, 85f, ink, bold)

    paint.color = Color.rgb(245, 228, 199)
    canvas.drawRoundRect(51f, 424f, 973f, 638f, 16f, 16f, paint)
    text("超出 20%", 80f, 520f, 76f, emphasis, bold)
    text("增项明细待补充", 82f, 591f, 54f, ink, Typeface.DEFAULT)
    return bitmap
}

private fun budgetReceiptBitmap(label: String, background: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(352, 122, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(background)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        textSize = 80f
        textAlign = Paint.Align.CENTER
    }
    val metrics = paint.fontMetrics
    canvas.drawText(label, bitmap.width / 2f, (bitmap.height - metrics.ascent - metrics.descent) / 2f, paint)
    return bitmap
}
