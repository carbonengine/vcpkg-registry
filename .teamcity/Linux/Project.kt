package Linux

import _Self.buildTypes.*
import jetbrains.buildServer.configs.kotlin.Project

val prBuild = RegistryCiBuild(CiPlatform.LINUX, "x64-linux-release", CiMode.PR, "amd64")

val nightlyBuilds = listOf("debug", "internal", "release", "trinitydev").map {
    RegistryCiBuild(CiPlatform.LINUX, "x64-linux-$it", CiMode.FULL, "amd64")
}

object Project : Project({
    id("Linux")
    name = "linux"

    buildType(prBuild)
    nightlyBuilds.forEach { buildType(it) }
})
