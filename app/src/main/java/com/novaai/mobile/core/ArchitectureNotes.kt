package com.novaai.mobile.core

/**
 * Stage 1 architecture boundary.
 *
 * Future stages should add interfaces here before implementing runtimes:
 * - LanguageModel: load/unload/generate
 * - Tool: name/description/input schema/execute
 * - AgentTask: persisted state/checkpoint/cancellation
 * - PluginDescriptor: signed manifest/permissions/tool declarations
 *
 * Do not execute arbitrary downloaded plugin code inside the app process.
 */
interface LocalCapability {
    val id: String
    val displayName: String
    val description: String
}
