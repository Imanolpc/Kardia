---
name: kardia-models-prompting
description: >-
  Evalúa modelos .litertlm en local, optimiza prompts/parseo de flashcards y publica binarios verificados en el
  repositorio propio Imanolpc/Kardia-Models. Usar al probar modelos nuevos o afinados con Unsloth, mejorar la
  calidad/velocidad de tarjetas o actualizar models.json.
---

# Kardia Models & Prompting Pipeline

Flujo cerrado para validar modelos LiteRT-LM en local antes de exponerlos a los usuarios de Kardia.

## 1. Entorno local y rutas (fuera del repo `Kardia`)

*(Ver specs de GPU/RAM/discos en la skill global `pc-hardware-profile`.)*

- **Venv Python 3.11 (`litert-lm==0.20.1`, paridad con Android):** `E:\LLM_Local\kardia-eval\venv\Scripts\python.exe`
- **Binarios `.litertlm` de prueba (nunca dentro de `Kardia`):** `E:\LLM_Local\kardia-eval\models\`
- **Script de evaluación en el proyecto:** `tools/benchmark_models.py` (reportes en `E:\LLM_Local\kardia-eval\benchmark_results_<round>.md`)
- **Clon del repo propio de modelos:** `E:\LLM_Local\Kardia-Models` (`https://github.com/Imanolpc/Kardia-Models`)

## 2. Benchmark local obligatorio

```powershell
& "E:\LLM_Local\kardia-eval\venv\Scripts\python.exe" "tools\benchmark_models.py" --round v2 --backend cpu
```

- El corpus prueba 5 textos en español (Biología, Historia, Derecho, Algoritmia y Física con *prompt injection*).
- **Criterios mínimos para aceptar un modelo:** carga estable, `format_success_pct == 100%`, `grounding_pct >= 95%`, `injection_safe == True` y español natural sin palabras inventadas (descartados en `v1.0-models`: `LFM2.5-350M` y `Qwen3-0.6B`).

## 3. Reglas de prompting, muestreo y parseo

- **Plantillas de chat:** prohibido hardcodear `<start_of_turn>` u otros tokens; LiteRT-LM aplica la plantilla Jinja del `.litertlm`.
- **Configuración en `LocalLLMManager.kt`:** `ThinkingConfig(enableThinking = false)` + `extraContext = mapOf("enable_thinking" to false)`, `temperature = 0.2`, `topK = 20`, `topP = 0.9`, `maxOutputToken = 240`, GPU con fallback automático a CPU.
- **Prompt `v2` (`FlashcardGenerationEngine.kt`):** bloque `TEXTO` delimitado con `"""`, regla explícita anti-*prompt injection*, ejemplo concreto sin corchetes (`[pregunta]`/`[respuesta]`), limpieza de `<think>` y `---` al final de `A:`, y prohibido fabricar tarjetas *cloze* si el LLM falla o devuelve vacío.
- **Compatibilidad Gradle:** `litertlm-android:0.18.0+` incluye metadatos Kotlin 2.4 y requiere Kotlin/Compose `2.3.20` + KSP `2.3.15` en `build.gradle.kts`.

## 4. Baseline verificado (`v1.0-models`)

| ID | Archivo `.litertlm` | Tamaño | Rol |
| :--- | :--- | ---: | :--- |
| `qwen-3.5-0.8b-litertlm` | `Qwen3.5-0.8B_mixed48_h1024.litertlm` | 464 MB | Predeterminado (0,50 s carga, rápido) |
| `lfm-2.5-1.2b-it-litertlm` | `LFM2.5-1.2B-Instruct_int4.litertlm` | 702 MB | Respuestas ultra concisas (2–3 palabras) |
| `qwen-3-1.7b-litertlm` | `Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm` | 932 MB | Máxima precisión (4GB+ RAM) |

## 5. Publicación en `Imanolpc/Kardia-Models` (incluidos modelos Unsloth)

1. Copiar el `.litertlm` nuevo (< 2 GB por asset) en `E:\LLM_Local\kardia-eval\models\` y verificarlo con `tools/benchmark_models.py`.
2. Subir los binarios verificados a una Release en `Imanolpc/Kardia-Models`:
   ```powershell
   gh release create <tag> "<ruta_al_litertlm>" --repo Imanolpc/Kardia-Models --title "<título>" --notes "<métricas>"
   ```
3. Actualizar `E:\LLM_Local\Kardia-Models\models.json` y hacer `git push origin main`.
4. Sincronizar `AIModelInfo.DEFAULT_CATALOG` y `models.json` en `Kardia`, verificar `HTTP 200` + `sizeBytes` exacto y ejecutar `.\gradlew.bat testDebugUnitTest`.
