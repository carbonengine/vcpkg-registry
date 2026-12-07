package MacOS

import _Self.buildTypes.*
import jetbrains.buildServer.configs.kotlin.Project

// arm64 release is also built for pull requests, all of them nightly.
val builds = listOf("debug", "internal", "release", "trinitydev").flatMap { config ->
    listOf(
        RegistryCiBuild(CiPlatform.MACOS, "arm64-osx-$config", "aarch64", pullRequests = config == "release"),
        RegistryCiBuild(CiPlatform.MACOS, "x64-osx-$config", "x86_64")
    )
}

object Project : Project({
    id("MacOS")
    name = "MacOS"

    builds.forEach { buildType(it) }
})
