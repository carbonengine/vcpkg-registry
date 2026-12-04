// Copyright © 2026 CCP ehf.

package _Self.buildTypes

import jetbrains.buildServer.configs.kotlin.*
import jetbrains.buildServer.configs.kotlin.triggers.schedule

/**
 * Builds every port for every triplet on the default branch. The builds attempt ports expected to fail and write the binary
 * cache so that the PR builds only need to compile what their change affects.
 *
 * Runs every night at midnight GMT, also when nothing changed, so that the cache is refreshed.
 */
object NightlyFullMatrix : BuildType({
    name = "Nightly full matrix"
    type = BuildTypeSettings.Type.COMPOSITE
    enablePersonalBuilds = false

    vcs {
        root(DslContext.settingsRootId)
    }

    dependencies {
        (Windows.builds + Linux.builds + MacOS.builds).forEach { build ->
            snapshot(build) {
                onDependencyFailure = FailureAction.ADD_PROBLEM
                reuseBuilds = ReuseBuilds.NO
            }
        }
    }

    triggers {
        schedule {
            schedulingPolicy = daily {
                hour = 0
                minute = 0
                timezone = "GMT"
            }
            branchFilter = "+:<default>"
            triggerBuild = always()
            withPendingChangesOnly = false
        }
    }
})
