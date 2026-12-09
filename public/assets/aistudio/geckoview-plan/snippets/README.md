# Snippets Index

Ready-to-use Kotlin skeletons — AI Studio ko context do ya directly adapt karo.

| File | Phase | Purpose |
|------|-------|---------|
| `GeckoRuntimeInit.kt` | 1.2 | Lazy GeckoRuntime singleton |
| `EngineAbstraction.kt` | 2.1 | EngineSession interface |
| `GeckoSessionRegistry.kt` | 2.2 | Session lifecycle (create/destroy) |
| `ExtensionManager.kt` | 3.1 | WebExtensionController wrapper |

## Notes

- Ye SKELETONS hain — compile karne ke liye GeckoView dependency + imports chahiye (phase 1.1)
- Package names `com.bansify.browser.*` match repo
- Implementations details task files me hain — snippets structure dete hain
- WebViewEngineSession ka delegation pattern: task 2.1 file padho
