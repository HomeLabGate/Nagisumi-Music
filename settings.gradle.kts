// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Pourya FA
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Nagisumi-Music"
include(":apps:music")
include(":core:common")
include(":core:contracts")
include(":core:crash")
include(":core:design")
include(":core:media")
include(":core:playback")
include(":core:servers")
