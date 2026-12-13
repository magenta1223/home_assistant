package com.homeassistant.platform.config

object AppConfig {
    const val DEFAULT_PORT              = 8080
    const val DEFAULT_HOST              = "127.0.0.1"
    const val CONFIG_KEY_DB_PATH        = "homeassistant.dbPath"
    const val ENV_VAR_EMBEDDING_MODEL       = "EMBEDDING_MODEL"
    const val ENV_VAR_HTTP_MEMBER_API_KEYS_JSON = "HTTP_MEMBER_API_KEYS_JSON"
    const val ENV_VAR_AGENT_TIMEOUT_SECONDS = "AGENT_TIMEOUT_SECONDS"
    const val ENV_VAR_MEMORY_METHOD         = "MEMORY_METHOD"
    const val DEFAULT_OLLAMA_HOST           = "127.0.0.1:11435"
    const val DEFAULT_OLLAMA_BASE_URL       = "http://$DEFAULT_OLLAMA_HOST"
    const val DEFAULT_OLLAMA_RUNTIME_DIR    = "runtime/ollama"
    const val DEFAULT_EMBEDDING_MODEL_NAME  = "hf.co/mradermacher/KURE-v3-GGUF:Q8_0"
    const val DEFAULT_EMBEDDING_VECTOR_SIZE = 1024
    const val DEFAULT_AGENT_TIMEOUT_SECONDS = 600L
    const val DEFAULT_MEMORY_METHOD         = "xmemory"
    const val DEFAULT_DB_PATH           = "db/homeAssistant.sqlite"
    /** Who push services may contact about the pushes this application signs (the VAPID subject). */
    const val WEB_PUSH_SUBJECT          = "https://github.com/magenta1223/home_assistant"
    const val ROUTE_HEALTH              = "/health"
    const val ROUTE_KNOWLEDGE_IMPORT_ANALYZE = "/api/knowledge/import/analyze"
    const val ROUTE_KNOWLEDGE_IMPORT_JOB = "/api/knowledge/import/jobs/{jobId}"
    const val ROUTE_EPISODE_CONVERSATION = "/api/episode/conversation"
    const val ROUTE_FINANCE_IMPORT = "/api/finance/import"
    const val ROUTE_FINANCE_SPENDING = "/api/finance/spending"
    const val ROUTE_FINANCE_ROUTING_FLOW = "/api/finance/routing-flow"
    const val ROUTE_FINANCE_PAYMENT_METHODS = "/api/finance/payment-methods"
    const val ROUTE_FINANCE_ROUTING_ACCOUNT = "/api/finance/routing-account"
    const val ROUTE_HOUSEHOLD = "/api/household"
    const val ROUTE_HOUSEHOLD_MEMBERS = "/api/household/members"
    const val ROUTE_HOUSEHOLD_MEMBER = "/api/household/members/{userId}"
    const val ROUTE_HOUSEHOLD_MEMBER_ROLE = "/api/household/members/{userId}/role"
    const val ROUTE_HOUSEHOLD_INVITATIONS = "/api/household/invitations"
    const val ROUTE_HOUSEHOLD_INVITATION = "/api/household/invitations/{invitationId}"
    const val ROUTE_HOUSEHOLD_JOIN = "/api/household/join"
    const val ROUTE_ADMIN_IMPORT_JOBS = "/api/admin/import-jobs"
    const val ROUTE_TODOS = "/api/todos"
    const val ROUTE_TODO = "/api/todos/{todoId}"
    const val ROUTE_TODO_ACCESS = "/api/todos/{todoId}/access"
    const val ROUTE_PUSH_KEY = "/api/push/key"
    const val ROUTE_PUSH_SUBSCRIPTIONS = "/api/push/subscriptions"
    const val ROUTE_CONTEXT_TOOLS = "/mcp"
}
