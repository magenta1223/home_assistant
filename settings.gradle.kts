rootProject.name = "homeAssistant-backend"

include(":app", ":shared-kernel", ":adapter-inbound", ":adapter-outbound", ":architecture-test")

include(":platform:config", ":platform:runtime", ":platform:llm", ":platform:persistence", ":platform:web")
include(":platform:notification:api", ":platform:notification:impl")

include(":feature:identity:api", ":feature:identity:impl")
include(":feature:sourceimport:api", ":feature:sourceimport:impl")
include(":feature:finance:api", ":feature:finance:impl")
include(":feature:todo:api", ":feature:todo:impl")
include(":feature:chat:api", ":feature:chat:impl")
include(":feature:memory:api", ":feature:memory:xmemory")
