package com.chaer.rumeng.content

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3

internal enum class ShowcaseModel { ImperialSeal, Portfolio, TigerTally }

/** Models use meters and face +Z. Their roots act as the pickup anchors. */
internal fun createShowcaseModel(model: ShowcaseModel): Entity = Entity().apply {
    when (model) {
        ShowcaseModel.ImperialSeal -> buildImperialSeal()
        ShowcaseModel.Portfolio -> buildPortfolio()
        ShowcaseModel.TigerTally -> buildTigerTally()
    }
}

private fun Entity.buildImperialSeal() {
    val jade = surface(Color4(.32f, .72f, .56f, 1f), roughness = .29f)
    val paleJade = surface(Color4(.62f, .86f, .69f, 1f), roughness = .29f)
    val darkJade = surface(Color4(.12f, .43f, .34f, 1f), roughness = .37f)
    val ink = surface(Color4(.62f, .19f, .14f, 1f))
    val gold = surface(Color4(.91f, .69f, .33f, 1f), metallic = .42f)

    // A stamp face, two carved shoulders and a broad finial read at arm's reach.
    block(Vector3(.144f, .015f, .114f), Vector3(0f, -.051f, 0f), ink, .004f)
    block(Vector3(.144f, .030f, .114f), Vector3(0f, -.031f, 0f), jade, .007f)
    block(Vector3(.129f, .005f, .103f), Vector3(0f, -.016f, 0f), gold)
    block(Vector3(.111f, .025f, .084f), Vector3(0f, -.005f, 0f), darkJade, .006f)
    block(Vector3(.049f, .051f, .053f), Vector3(0f, .021f, 0f), jade, .010f)
    block(Vector3(.089f, .026f, .065f), Vector3(0f, .051f, 0f), paleJade, .012f)
    round(.018f, Vector3(0f, .062f, .007f), paleJade)
    for (x in listOf(-.043f, .043f)) {
        round(.014f, Vector3(x, .015f, .008f), jade)
    }

    // A small recessed emblem on the visible side of the base.
    block(Vector3(.034f, .016f, .003f), Vector3(0f, -.030f, .057f), darkJade, .001f)
    block(Vector3(.016f, .005f, .002f), Vector3(0f, -.030f, .059f), gold, .0008f)
}

private fun Entity.buildPortfolio() {
    val binding = surface(Color4(.13f, .15f, .19f, 1f), roughness = .76f)
    val cover = surface(Color4(.26f, .30f, .37f, 1f), roughness = .65f)
    val paper = surface(Color4(.89f, .85f, .74f, 1f), roughness = .72f)
    val gold = surface(Color4(.93f, .70f, .31f, 1f), metallic = .46f)

    block(Vector3(.174f, .111f, .024f), Vector3(0f, 0f, 0f), binding, .006f)
    block(Vector3(.150f, .098f, .017f), Vector3(.009f, -.003f, .001f), paper, .003f)
    block(Vector3(.160f, .106f, .006f), Vector3(-.003f, .001f, .014f), cover, .0025f)
    block(Vector3(.018f, .110f, .029f), Vector3(-.076f, 0f, 0f), binding, .005f)
    block(Vector3(.068f, .005f, .002f), Vector3(.009f, .028f, .018f), gold, .001f)
    block(Vector3(.047f, .003f, .002f), Vector3(-.001f, .015f, .018f), gold, .001f)
    block(Vector3(.031f, .021f, .007f), Vector3(.070f, -.031f, .017f), gold, .003f)
    block(Vector3(.017f, .010f, .003f), Vector3(.070f, -.031f, .021f), binding, .001f)
}

private fun Entity.buildTigerTally() {
    val bronze = surface(Color4(.52f, .30f, .13f, 1f), metallic = .35f)
    val brass = surface(Color4(.74f, .48f, .23f, 1f), metallic = .38f)
    val inlay = surface(Color4(.94f, .71f, .34f, 1f), metallic = .36f)
    val patina = surface(Color4(.19f, .25f, .21f, 1f), roughness = .65f)

    // Offset bronze halves and a visible dark seam suggest the paired tally.
    block(Vector3(.075f, .040f, .044f), Vector3(-.039f, .002f, 0f), bronze, .012f)
    block(Vector3(.074f, .035f, .044f), Vector3(.041f, .002f, 0f), brass, .012f)
    block(Vector3(.009f, .028f, .034f), Vector3(.001f, .002f, 0f), patina, .003f)
    block(Vector3(.052f, .029f, .041f), Vector3(-.061f, .019f, 0f), bronze, .010f)
    block(Vector3(.025f, .015f, .035f), Vector3(-.079f, .010f, .002f), brass, .006f)
    round(.009f, Vector3(-.064f, .031f, .012f), bronze)
    round(.0055f, Vector3(-.067f, .020f, .021f), inlay)
    block(Vector3(.029f, .019f, .039f), Vector3(-.050f, -.025f, 0f), bronze, .006f)
    block(Vector3(.032f, .019f, .039f), Vector3(.047f, -.024f, 0f), brass, .006f)
    round(.011f, Vector3(.073f, .023f, 0f), brass)
    round(.010f, Vector3(.079f, .033f, 0f), brass)

    for (x in listOf(-.034f, -.018f, .017f, .033f, .049f)) {
        block(Vector3(.004f, .017f, .002f), Vector3(x, .004f, .022f), inlay, .0008f)
    }
}

private fun surface(color: Color4, roughness: Float = .46f, metallic: Float = .06f): PhysicallyBasedMaterial =
    PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
        setBaseColor(color)
        setRoughness(roughness)
        setMetallic(metallic)
    }

private fun Entity.block(size: Vector3, at: Vector3, material: PhysicallyBasedMaterial, bevel: Float = .0015f) {
    attach(MeshResource.createBox(size, bevel), at, material)
}

private fun Entity.round(radius: Float, at: Vector3, material: PhysicallyBasedMaterial) {
    attach(MeshResource.createSphere(radius), at, material)
}

private fun Entity.attach(mesh: MeshResource, at: Vector3, material: PhysicallyBasedMaterial) {
    addChild(Entity().apply {
        components.set(ModelComponent(mesh, material))
        components[TransformComponent::class.java]?.setPosition(at)
    })
}
