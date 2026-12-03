package Linux

import _Self.buildTypes.*
import jetbrains.buildServer.configs.kotlin.Project

// The release triplet is also built for pull requests, all of them nightly.
val builds = listOf("debug", "internal", "release", "trinitydev").map {
    RegistryCiBuild(CiPlatform.LINUX, "x64-linux-$it", "amd64", pullRequests = it == "release")
}

object Project : Project({
    id("Linux")
    name = "linux"

    builds.forEach { buildType(it) }
})
