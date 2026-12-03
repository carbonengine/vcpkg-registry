// Copyright © 2026 CCP ehf.

package _Self.buildTypes

import jetbrains.buildServer.configs.kotlin.*
import jetbrains.buildServer.configs.kotlin.triggers.schedule

/**
 * Builds every port for every triplet on the default branch. Attempts ports expected to fail, and writes the binary
 * cache so that the PR builds only need to compile what their change affects.
 */
object NightlyFullMatrix : BuildType({
    name = "Nightly full matrix"
    type = BuildTypeSettings.Type.COMPOSITE
    enablePersonalBuilds = false

    vcs {
        root(DslContext.settingsRootId)
    }

    dependencies {
        (Windows.nightlyBuilds + Linux.nightlyBuilds + MacOS.nightlyBuilds).forEach { build ->
            snapshot(build) {
                onDependencyFailure = FailureAction.ADD_PROBLEM
                reuseBuilds = ReuseBuilds.NO
            }
        }
    }

    triggers {
        schedule {
            schedulingPolicy = daily {
                hour = 2
            }
            branchFilter = "+:<default>"
            triggerBuild = always()
            withPendingChangesOnly = false
        }
    }
})
