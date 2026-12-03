// Copyright © 2026 CCP ehf.

package _Self.buildTypes

import jetbrains.buildServer.configs.kotlin.*
import jetbrains.buildServer.configs.kotlin.buildFeatures.PullRequests
import jetbrains.buildServer.configs.kotlin.buildFeatures.commitStatusPublisher
import jetbrains.buildServer.configs.kotlin.buildFeatures.dockerSupport
import jetbrains.buildServer.configs.kotlin.buildFeatures.freeDiskSpace
import jetbrains.buildServer.configs.kotlin.buildFeatures.perfmon
import jetbrains.buildServer.configs.kotlin.buildFeatures.provideAwsCredentials
import jetbrains.buildServer.configs.kotlin.buildFeatures.pullRequests
import jetbrains.buildServer.configs.kotlin.buildFeatures.runInDocker
import jetbrains.buildServer.configs.kotlin.buildFeatures.sshAgent
import jetbrains.buildServer.configs.kotlin.buildSteps.exec
import jetbrains.buildServer.configs.kotlin.buildSteps.powerShell
import jetbrains.buildServer.configs.kotlin.buildSteps.script
import jetbrains.buildServer.configs.kotlin.triggers.vcs

/*
 * Commit of microsoft/vcpkg used for the vcpkg tool and as the default registry baseline. It must be reachable from
 * the branch the MicrosoftVcpkg VCS root checks out (https://github.com/microsoft/vcpkg.git).
 *
 * The registry as a whole has to resolve against one baseline, so this must be at least as new as the newest baseline
 * any consumer pins: the ports ask for e.g. directx-dxc >= 2026-05-27 and lemon-parser-generator >= 3.39.3#1, which
 * the older baselines some components still pin (242ac69...) don't have. This is trinity's, audio's and carbon-port's.
 */
const val MICROSOFT_VCPKG_BASELINE = "afa249f12f52ed8a3b919f195495ba8b330288d1"

const val LINUX_BUILD_IMAGE = "906334554726.dkr.ecr.eu-west-1.amazonaws.com/carbon-linux-gcc:0"

enum class CiPlatform(val python: String) {
    WINDOWS("python"),
    LINUX("python3"),
    MACOS("python3")
}

private fun BuildFeatures.commonFeatures(platform: CiPlatform) {
    perfmon {
    }
    freeDiskSpace {
        requiredSpace = "30gb"
        failBuild = true
    }
    sshAgent {
        teamcitySshKey = "ccpgames-carbon"
    }
    provideAwsCredentials {
        awsConnectionId = "Carbon_AwsVcpkgBinaryCacheServiceAccount"
    }
    if (platform == CiPlatform.LINUX) {
        runInDocker {
            id = "RunInDocker"
            dockerImage = LINUX_BUILD_IMAGE
            dockerRunParameters = "--user=1001:1001"
        }
        dockerSupport {
            loginToRegistry = on {
                dockerRegistryId = "PROJECT_EXT_156"
            }
        }
    }
}

private fun BuildFeatures.pullRequestFeatures() {
    pullRequests {
        vcsRootExtId = "${DslContext.settingsRootId.id}"
        provider = github {
            authType = token {
                token = "%GITHUB_CARBON_PAT%"
            }
            filterAuthorRole = PullRequests.GitHubRoleFilter.EVERYBODY
        }
    }
    commitStatusPublisher {
        publisher = github {
            githubUrl = "https://api.github.com"
            authType = personalToken {
                token = "%GITHUB_CARBON_PAT%"
            }
        }
    }
}

private fun Requirements.agentRequirements(platform: CiPlatform, agentArchitecture: String?) {
    when (platform) {
        CiPlatform.WINDOWS -> startsWith("teamcity.agent.jvm.os.name", "Windows Server")
        CiPlatform.LINUX -> {
            startsWith("teamcity.agent.jvm.os.name", "Linux")
            noLessThanVer("env.FENRIS_AGENT_VERSION", "1.0.0")
        }
        CiPlatform.MACOS -> startsWith("teamcity.agent.jvm.os.name", "Mac OS X")
    }
    if (agentArchitecture != null) {
        startsWith("teamcity.agent.jvm.os.arch", agentArchitecture)
    }
}

private const val REGISTRY_DIR = "registry"
private const val CI_SCRIPT = "carbon_pipeline_tools/carbon/vcpkg-registry-ci.py"
private const val CI_WORK_DIR = "%teamcity.build.checkoutDir%/ci-work"
private const val VCPKG_DIR = "vcpkg"
// vcpkg keeps the logs of ports that failed to build (successful ones are cleaned), per scenario: ci-work/<scenario>/b/<port>
private const val BUILD_LOGS = "ci-work/**/b/**/*.log => vcpkg-logs.zip"

/**
 * Resolves and builds every port of the registry for one triplet, with the checked out commit as the registry.
 * See carbon-pipeline-tools' carbon/vcpkg-registry-ci.py. vcpkg's ABI hashes and the binary cache restrict compiling
 * to the ports a change affects.
 *
 * The script picks its mode from the branch: the default branch (nightly) attempts everything and populates the
 * binary cache, other branches (pull requests) skip expected failures and only read the cache.
 *
 * @param pullRequests also build pull requests, gated by [RegistryChecks]
 */
class RegistryCiBuild(platform: CiPlatform, triplet: String, agentArchitecture: String? = null, pullRequests: Boolean = false) : BuildType({
    id("Build $triplet".toId())
    name = triplet

    enablePersonalBuilds = false
    artifactRules = BUILD_LOGS

    params {
        param("triplet", triplet)
        // The script downgrades readwrite to read for everything but the default branch
        param("env.VCPKG_BINARY_SOURCES", "clear;x-aws,s3://vcpkg-binary-cache-static/cache/,readwrite")
        param("env.X_VCPKG_REGISTRIES_CACHE", "$CI_WORK_DIR/regcache")
        // Caps vcpkg's parallelism. With vcpkg-tool >= 2026-09-26 (the pinned baseline has 2026-10-29) it also makes
        // binary cache restores from S3 concurrent, which matters with ~140 packages per build. Same as the components.
        param("env.VCPKG_MAX_CONCURRENCY", "8")
    }

    vcs {
        root(DslContext.settingsRootId, "+:. => $REGISTRY_DIR")
        root(AbsoluteId("CarbonPipelineTools"), "+:. => carbon_pipeline_tools")
        root(AbsoluteId("MicrosoftVcpkg"), "+:. => $VCPKG_DIR")
        // vcpkg resolves the registry through git, which needs a real repository with the commit's history
        checkoutMode = CheckoutMode.ON_AGENT
        cleanCheckout = true
    }

    steps {
        exec {
            name = "Resolve and build all ports"
            path = platform.python
            arguments = "$CI_SCRIPT build --registry-dir $REGISTRY_DIR --triplet %triplet% " +
                    "--mode auto --default-branch %teamcity.build.branch.is_default% " +
                    "--vcpkg-root %teamcity.build.checkoutDir%/$VCPKG_DIR --vcpkg-ref $MICROSOFT_VCPKG_BASELINE --work-dir $CI_WORK_DIR"
        }
        // Same as the components: show why a port failed in the build log, the full logs are archived as an artifact
        if (platform == CiPlatform.WINDOWS) {
            powerShell {
                name = "Print vcpkg logs"
                executionMode = BuildStep.ExecutionMode.RUN_ON_FAILURE
                scriptMode = script {
                    content = """
                        Get-ChildItem "%teamcity.build.checkoutDir%/ci-work/*/b/*/*-err.log", "%teamcity.build.checkoutDir%/ci-work/*/b/*/*-out.log" -ErrorAction SilentlyContinue | ForEach-Object {
                            Write-Host "==> ${'$'}_ <=="
                            Get-Content ${'$'}_ -Tail 60
                        }
                    """.trimIndent()
                }
            }
        } else {
            script {
                name = "Print vcpkg logs"
                executionMode = BuildStep.ExecutionMode.RUN_ON_FAILURE
                scriptContent = """
                    tail -n 60 %teamcity.build.checkoutDir%/ci-work/*/b/*/*-err.log %teamcity.build.checkoutDir%/ci-work/*/b/*/*-out.log || true
                """.trimIndent()
            }
        }
    }

    if (pullRequests) {
        dependencies {
            // No point compiling anything when the manifests or the versions database are broken
            snapshot(RegistryChecks) {
                onDependencyFailure = FailureAction.FAIL_TO_START
            }
        }
        triggers {
            vcs {
                triggerRules = "+:root=${DslContext.settingsRootId.id}:."
                branchFilter = "+pr:*"
            }
        }
    }

    features {
        commonFeatures(platform)
        if (pullRequests) {
            pullRequestFeatures()
        }
    }

    requirements {
        agentRequirements(platform, agentArchitecture)
    }
})

/** Fast, no compiling: manifest formatting and versions database consistency. Runs first on every PR. */
object RegistryChecks : BuildType({
    name = "Manifest and version checks"
    enablePersonalBuilds = false

    vcs {
        root(DslContext.settingsRootId, "+:. => $REGISTRY_DIR")
        root(AbsoluteId("CarbonPipelineTools"), "+:. => carbon_pipeline_tools")
        root(AbsoluteId("MicrosoftVcpkg"), "+:. => $VCPKG_DIR")
        checkoutMode = CheckoutMode.ON_AGENT
        cleanCheckout = true
    }

    steps {
        exec {
            name = "Check manifests and versions database"
            path = CiPlatform.LINUX.python
            arguments = "$CI_SCRIPT check --registry-dir $REGISTRY_DIR --vcpkg-root %teamcity.build.checkoutDir%/$VCPKG_DIR --vcpkg-ref $MICROSOFT_VCPKG_BASELINE"
        }
    }

    triggers {
        vcs {
            triggerRules = "+:root=${DslContext.settingsRootId.id}:."
            branchFilter = "+pr:*"
        }
    }

    features {
        commonFeatures(CiPlatform.LINUX)
        pullRequestFeatures()
    }

    requirements {
        agentRequirements(CiPlatform.LINUX, "amd64")
    }
})
