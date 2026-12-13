package com.chaer.rumeng.content

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3

internal fun createShowcaseThemedStation(model: ShowcaseModel, side: ShowcaseSide): Entity? = when (model) {
    ShowcaseModel.ImperialSeal -> Entity().apply { buildDocumentStand(side) }
    ShowcaseModel.Portfolio -> Entity().apply { buildOfficeTray(side) }
    ShowcaseModel.TigerTally -> null
}

private fun Entity.buildDocumentStand(side: ShowcaseSide) {
    val invitation = side == ShowcaseSide.Left
    val lacquer = stationMaterial(Color4(.18f, .068f, .047f, 1f), .36f)
    val silk = stationMaterial(
        if (invitation) Color4(.55f, .34f, .12f, 1f) else Color4(.43f, .072f, .058f, 1f),
        roughness = .69f,
    )
    val paper = stationMaterial(
        if (invitation) Color4(.91f, .79f, .54f, 1f) else Color4(.86f, .80f, .67f, 1f),
        roughness = .84f,
    )
    val brass = stationMaterial(Color4(.78f, .53f, .23f, 1f), .38f, metallic = .52f)

    stationBlock(Vector3(.230f, .022f, .165f), Vector3(0f, -.052f, 0f), lacquer, .006f)
    stationBlock(Vector3(.216f, .006f, .151f), Vector3(0f, -.042f, 0f), silk, .002f)
    // The sheet and the tray insert share the same contact height.
    stationBlock(Vector3(.180f, .003f, .119f), Vector3(0f, -.0385f, 0f), paper, .001f)
    for (x in listOf(-.091f, .091f)) {
        stationBlock(Vector3(.013f, .011f, .139f), Vector3(x, -.038f, 0f), brass, .004f)
    }
    for (z in listOf(-.070f, .070f)) {
        stationBlock(Vector3(.070f, .003f, .004f), Vector3(0f, -.039f, z), brass, .0008f)
    }
}

private fun Entity.buildOfficeTray(side: ShowcaseSide) {
    val approval = side == ShowcaseSide.Left
    val shell = stationMaterial(
        if (approval) Color4(.56f, .44f, .29f, 1f) else Color4(.17f, .23f, .33f, 1f),
        roughness = .42f,
        metallic = if (approval) .64f else .38f,
    )
    val liner = stationMaterial(
        if (approval) Color4(.29f, .24f, .18f, 1f) else Color4(.24f, .29f, .37f, 1f),
        roughness = .82f,
    )
    val trim = stationMaterial(
        if (approval) Color4(.75f, .61f, .40f, 1f) else Color4(.43f, .52f, .63f, 1f),
        roughness = .40f,
        metallic = .52f,
    )

    stationBlock(Vector3(.240f, .016f, .160f), Vector3(0f, -.047f, 0f), shell, .005f)
    stationBlock(Vector3(.215f, .002f, .135f), Vector3(0f, -.038f, 0f), liner, .0006f)
    for (x in listOf(-.114f, .114f)) {
        stationBlock(Vector3(.012f, .021f, .152f), Vector3(x, -.0345f, 0f), shell, .003f)
        stationBlock(Vector3(.004f, .002f, .100f), Vector3(x, -.024f, -.009f), trim, .0006f)
    }
    stationBlock(Vector3(.220f, .021f, .012f), Vector3(0f, -.0345f, -.074f), shell, .003f)
    // A lower front lip keeps the entry readable from the player's side.
    stationBlock(Vector3(.220f, .006f, .010f), Vector3(0f, -.037f, .075f), shell, .0015f)
}

private fun stationMaterial(color: Color4, roughness: Float, metallic: Float = .04f): PhysicallyBasedMaterial =
    PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
        setBaseColor(color)
        setRoughness(roughness)
        setMetallic(metallic)
    }

private fun Entity.stationBlock(size: Vector3, at: Vector3, material: PhysicallyBasedMaterial, bevel: Float) {
    addChild(Entity().apply {
        components.set(ModelComponent(MeshResource.createBox(size, bevel), material))
        components[TransformComponent::class.java]?.setPosition(at)
    })
}
