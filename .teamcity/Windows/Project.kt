package Windows

import _Self.buildTypes.*
import jetbrains.buildServer.configs.kotlin.Project

// Only the v145 triplets are maintained, the unsuffixed x64-windows-* (v141) triplets are legacy and not tested.
// The release triplet is also built for pull requests, all of them nightly.
val builds = listOf("debug", "internal", "release", "trinitydev").map {
    RegistryCiBuild(CiPlatform.WINDOWS, "x64-windows-145-$it", pullRequests = it == "release")
}

object Project : Project({
    id("Windows")
    name = "Windows"

    builds.forEach { buildType(it) }
})
