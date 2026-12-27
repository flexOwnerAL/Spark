pluginManagement {
    repositories {
        maven { url = uri("file:///home/hatch/workspace/md3-build/local-maven") }
        maven { url = uri("file:///home/hatch/workspace/md3-build/local-maven") }
        maven { url = uri("file:///home/hatch/workspace/md3-build/local-maven") }
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven { url = uri("file:///home/hatch/workspace/md3-build/local-maven") }
        maven { url = uri("file:///home/hatch/workspace/md3-build/local-maven") }
    }
}

rootProject.name = "MD3Agent"
include(":app")
