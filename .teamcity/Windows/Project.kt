package Windows

import _Self.buildTypes.*
import jetbrains.buildServer.configs.kotlin.Project

// Only the v145 triplets are maintained, the unsuffixed x64-windows-* (v141) triplets are legacy and not tested.
val prBuild = RegistryCiBuild(CiPlatform.WINDOWS, "x64-windows-145-release", CiMode.PR)

val nightlyBuilds = listOf("debug", "internal", "release", "trinitydev").map {
    RegistryCiBuild(CiPlatform.WINDOWS, "x64-windows-145-$it", CiMode.FULL)
}

object Project : Project({
    id("Windows")
    name = "Windows"

    buildType(prBuild)
    nightlyBuilds.forEach { buildType(it) }
})
