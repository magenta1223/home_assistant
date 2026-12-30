plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "homeAssistant-backend"

include(":app", ":shared-kernel", ":architecture-test", ":web")

include(":platform:runtime", ":platform:llm", ":platform:persistence", ":platform:web")
include(":platform:notification:api", ":platform:notification:impl")
include(":platform:liveupdate:api", ":platform:liveupdate:impl")

include(":feature:identity:api", ":feature:identity:impl")
include(":feature:sourceimport:api", ":feature:sourceimport:impl")
include(":feature:finance:api", ":feature:finance:impl")
include(":feature:todo:api", ":feature:todo:impl")
include(":feature:calendar:api", ":feature:calendar:impl")
include(":feature:chat:api", ":feature:chat:impl")
include(":feature:memory:api", ":feature:memory:xmemory")
