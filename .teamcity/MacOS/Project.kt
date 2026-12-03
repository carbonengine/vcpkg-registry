package MacOS

import _Self.buildTypes.*
import jetbrains.buildServer.configs.kotlin.Project

val prBuild = RegistryCiBuild(CiPlatform.MACOS, "arm64-osx-release", CiMode.PR, "aarch64")

val nightlyBuilds = listOf("debug", "internal", "release", "trinitydev").flatMap { config ->
    listOf(
        RegistryCiBuild(CiPlatform.MACOS, "arm64-osx-$config", CiMode.FULL, "aarch64"),
        RegistryCiBuild(CiPlatform.MACOS, "x64-osx-$config", CiMode.FULL, "x86_64")
    )
}

object Project : Project({
    id("MacOS")
    name = "MacOS"

    buildType(prBuild)
    nightlyBuilds.forEach { buildType(it) }
})
