package _Self

import _Self.buildTypes.*
import jetbrains.buildServer.configs.kotlin.*
import jetbrains.buildServer.configs.kotlin.Project


object Project : Project({

    description = "CI for https://github.com/carbonengine/vcpkg-registry: resolves and builds every port of the registry as the proposed change would leave it"

    params {
        /* Ref of carbon-pipeline-tools the CarbonPipelineTools VCS root checks out. Point it at refs/pull/<N>/head to
           test a pipeline-tools PR. Before changing it, make sure to disable automatic settings synchronization on teamcity */
        param("carbon-pipeline-tools-ref", "refs/heads/feat-vcpkg-registry-ci")
    }

    subProject(Windows.Project)
    subProject(MacOS.Project)
    subProject(Linux.Project)

    buildType(RegistryChecks)
    buildType(NightlyFullMatrix)
})
