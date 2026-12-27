# Investigación de Modelos On-Device y Plan de Fine-Tuning en Local (RTX 3080 Ti)

**Proyecto:** Kardia — Generador de Flashcards de Repetición Espaciada (Anki)  
**Motor de Inferencia:** Google LiteRT-LM / MediaPipe GenAI (`.task` / `.bin`)  
**Hardware de Entrenamiento Local:** NVIDIA GeForce RTX 3080 Ti (12 GB GDDR6X VRAM, Ampere)  
**Fecha:** Octubre 2026  

---

## 1. Catálogo de Modelos On-Device Propuesto para Kardia

Para garantizar que Kardia funcione fluidamente en un rango amplio de smartphones Android (desde terminales económicos con 3 GB de RAM hasta gamas medias/altas con 6-8 GB), se establece un catálogo de **4 modelos complementarios**.

Cada uno cubre un perfil de hardware y una necesidad de usuario específica:

| Modelo | ID de Catálogo | Tamaño Cuantizado (int4) | RAM Libre Recomendada | Perfil de Dispositivo Objetivo | Puntos Fuertes Principales |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Qwen 2.5 1.5B IT** | `qwen-2.5-1.5b-it-int4` | **~1.07 GB** (1.150 MB) | **4.096 MB (4 GB)** | Gama Media / Recomendado | Máxima precisión en español, cero desvíos de formato `Q:/A:`, comprensión profunda de textos técnicos y médicos. |
| **Gemma 3 1B IT** | `gemma-3-1b-it-int4` | **~715 MB** (750 MB) | **3.072 MB (3 GB)** | Estándar / Equilibrado | Desarrollado por Google con optimización nativa para el compilador LiteRT, bajo consumo energético y velocidad de tokenización. |
| **Llama 3.2 1B IT** | `llama-3.2-1b-it-int4` | **~686 MB** (720 MB) | **3.072 MB (3 GB)** | Estándar / Ligero | Optimizado por Meta para NPU móviles (Qualcomm Snapdragon / Hexagon), excelente seguimiento de restricciones de longitud. |
| **SmolLM2 360M IT** | `smollm2-360m-it` | **~267 MB** (280 MB) | **2.048 MB (2 GB)** | Entrada / Ultra Rápido | Instantáneo, descarga mínima en segundos, apto para teléfonos antiguos o con memoria RAM muy ajustada. |

### Detalle de Ventajas por Modelo

#### 1. Qwen 2.5 1.5B Instruct (Máxima Precisión)
* **Ventajas:** Es el modelo con mayor rendimiento semántico y matemático en la franja sub-2B. Su entrenamiento multilingüe le confiere una fluidez en español idéntica a modelos de 7B. Es el más estricto respetando la restricción de «respuesta en 1 a 4 palabras».
* **Casos de uso:** Temarios de oposiciones, apuntes universitarios de derecho, historia o medicina donde la exactitud es innegociable.

#### 2. Gemma 3 1B Instruct (Equilibrado y Nativo Google)
* **Ventajas:** Al ser del ecosistema Google, su compatibilidad con la biblioteca `com.google.mediapipe:tasks-genai` / LiteRT es nativa al 100%. Los kernels de ejecución GPU/NPU están altamente pulidos para este grafo computacional, generando menor sobrecalentamiento del teléfono.
* **Casos de uso:** Uso general diario, equilibrio ideal entre velocidad y calidad para textos divulgativos.

#### 3. Llama 3.2 1B Instruct (Meta Edge AI)
* **Ventajas:** Meta diseñó esta familia pensando expresamente en inferencia móvil en segundo y primer plano. Tiene una latencia de inicio (Time to First Token) bajísima y aprovecha al máximo la NPU en dispositivos con Snapdragon.
* **Casos de uso:** Estudiantes que procesan bloques de texto continuos y buscan agilidad máxima.

#### 4. SmolLM2 360M Instruct (Ultra Rápido y Ligero)
* **Ventajas:** Supera ampliamente a su predecesor (SmolLM 135M) gracias a su dataset de entrenamiento sintético curado. Pesa menos de 300 MB, por lo que los usuarios en redes 4G/3G pueden descargarlo al instante.
* **Casos de uso:** Teléfonos de gama baja (2-3 GB RAM), usuarios con poco almacenamiento disponible, o apuntes sencillos (listas de vocabulario, fechas clave).

---

## 2. Análisis del Hardware Local: NVIDIA GeForce RTX 3080 Ti

La **RTX 3080 Ti** es una tarjeta de nivel profesional para entusiastas con especificaciones excepcionales para el afinado de modelos pequeños (SLMs):
* **VRAM:** 12 GB GDDR6X (ancho de banda de 912 GB/s).
* **Núcleos CUDA:** 10.240.
* **Tensor Cores:** 320 (3ª generación Ampere, soporte nativo FP16 y BF16).

### ¿Qué podemos entrenar exactamente con 12 GB de VRAM?

| Técnica | Tamaño del Modelo | VRAM Ocupada | ¿Viable en RTX 3080 Ti? |
| :--- | :--- | :--- | :--- |
| **QLoRA (4-bit base + adaptadores LoRA 16-bit)** | **0.5B a 1.5B** | **~4.5 GB - 6 GB** | **100% Óptimo** (permite context length 2048 y batch size 4-8). |
| **QLoRA (4-bit)** | **3B** (Llama 3.2 3B / Qwen 3B) | **~7.5 GB - 9 GB** | **100% Viable** (batch size 2-4 con gradient accumulation). |
| **LoRA Estándar (16-bit base)** | **1B** (Gemma 3 1B / Llama 1B) | **~8 GB - 10.5 GB** | **100% Viable**. |
| **Full Fine-Tuning (todas las capas)** | **360M a 500M** | **~8 GB - 11 GB** | **Viable** (sin adaptadores LoRA). |

> [!NOTE]
> Para el rango de modelos de Kardia (360M a 1.5B), **la 3080 Ti va muy desahogada**. No sufrirás problemas de memoria (OOM) y el entrenamiento de 5.000 ejemplos tomará aproximadamente **20 a 40 minutos**.

---

## 3. Plan Paso a Paso: Desde la Obtención del Dataset hasta el Despliegue

```mermaid
flowchart TD
    subgraph FASE1["Fase 1: Preparación del Dataset"]
        A1["Descarga de Datasets Públicos<br>(Ankiweb, SQuAD-es, MedQuAD-es)"] --> A2["Filtrado & Normalización<br>(Regla 1-4 palabras, deduplicación)"]
        A2 --> A3["Formato de Entrenamiento<br>(Alpaca / ChatML JSONL)"]
    end

    subgraph FASE2["Fase 2: Configuración del Entorno"]
        B1["Windows 11 / WSL2 + Ubuntu 22.04"] --> B2["PyTorch + CUDA 12.x"]
        B2 --> B3["Instalación de Unsloth / Hugging Face SFTTrainer"]
    end

    subgraph FASE3["Fase 3: Entrenamiento QLoRA"]
        C1["Cargar Modelo Base en 4 bits"] --> C2["Configurar LoRA (r=16, alpha=32)"]
        C2 --> C3["Entrenamiento (3 épocas, ~30 min en 3080 Ti)"]
    end

    subgraph FASE4["Fase 4: Fusión y Exportación LiteRT"]
        D1["model.merge_and_unload() -> FP16"] --> D2["Conversión con MediaPipe / ai-edge-torch"]
        D2 --> D3["Cuantización int4 -> Archivo .task / .bin"]
    end

    subgraph FASE5["Fase 5: Despliegue OTA"]
        E1["Subir modelo afinado a Hugging Face"] --> E2["Actualizar models.json en Kardia"]
    end

    FASE1 --> FASE2
    FASE2 --> FASE3
    FASE3 --> FASE4
    FASE4 --> FASE5
```

---

### Fase 1: Obtención y Curación del Dataset

El objetivo del afinado no es enseñarle idioma al modelo, sino enseñarle **la función especializada de Kardia**:
1. Recibir un fragmento de apuntes.
2. Formular una pregunta de repetición espaciada clara y concisa (`Q:`).
3. Responder con el concepto clave en **1 a 4 palabras estrictas** (`A:`).

#### 1.1. Fuentes de datos recomendadas
* **SQuAD-es / QA-es:** Datasets de lectura comprensiva en español con respuestas cortas basadas en texto.
* **Datasets de Medicina / Biología / Derecho en español:** (ej. MedQuAD adaptado, flashcards de anatomía de AnkiWeb).
* **Generación sintética con modelos grandes (Teacher-Student):** Puedes pasar un corpus de apuntes a Gemini / Claude / GPT-4o para que genere 3.000 ejemplos exactos del formato requerido por Kardia.

#### 1.2. Script de filtrado y saneado (Python)
Debemos filtrar el dataset con reglas duras:
* Eliminar pares donde `A:` tenga más de 4 palabras.
* Eliminar respuestas con prefijos como *"La respuesta es..."* o *"El concepto clave es..."*.
* Asegurar que la respuesta `A:` esté presente literalmente en el texto de entrada.

```python
# Ejemplo de validación en Python
def validar_ejemplo(contexto: str, pregunta: str, respuesta: str) -> bool:
    palabras_resp = respuesta.strip().split()
    if len(palabras_resp) == 0 or len(palabras_resp) > 4:
        return False
    if respuesta.lower() not in contexto.lower():
        return False  # Evitar alucinaciones externas
    return True
```

#### 1.3. Estructura final del dataset (`kardia_dataset.jsonl`)
Utilizaremos el formato estándar de instrucciones (compatible con el prompt actual de Kardia):

```json
{"instruction": "Lee este texto y extrae 1 pregunta directa de estudio con su respuesta corta (1 a 4 palabras).", "input": "La mitocondria es un orgánulo celular encargado de producir la mayor parte de la energía de la célula mediante la respiración celular y la síntesis de ATP.", "output": "Q: ¿Qué orgánulo celular sintetiza ATP mediante la respiración celular?\nA: Mitocondria"}
```

---

### Fase 2: Configuración del Entorno Local

Recomendamos utilizar **WSL2 (Windows Subsystem for Linux)** con Ubuntu 22.04 o entorno nativo de Python en Windows con soporte CUDA.

#### Paquetes esenciales:
```bash
# 1. Crear entorno virtual
conda create -n kardia-train python=3.10 -y
conda activate kardia-train

# 2. PyTorch con soporte CUDA 12.1+
pip install torch torchvision torchaudio --index-url https://download.pytorch.org/whl/cu121

# 3. Unsloth (acelera 2x-5x el entrenamiento y reduce 70% la VRAM)
pip install "unsloth[colab-new] @ git+https://github.com/unslothai/unsloth.git"
pip install --no-deps trl peft accelerate bitsandbytes
```

---

### Fase 3: Script de Entrenamiento LoRA / QLoRA en la RTX 3080 Ti

Este script carga el modelo base en 4 bits, inserta los adaptadores LoRA y entrena el modelo optimizando el uso de los 12 GB de la 3080 Ti.

```python
import torch
from unsloth import FastLanguageModel
from datasets import load_dataset
from trl import SFTTrainer
from transformers import TrainingArguments

# 1. Configuración del modelo (ejemplo con Qwen 2.5 1.5B o Gemma 3 1B)
max_seq_length = 2048
model_name = "Qwen/Qwen2.5-1.5B-Instruct"

model, tokenizer = FastLanguageModel.from_pretrained(
    model_name = model_name,
    max_seq_length = max_seq_length,
    load_in_4bit = True, # QLoRA: base en 4 bits para ahorrar VRAM
    dtype = torch.bfloat16 if torch.cuda.is_bf16_supported() else torch.float16,
)

# 2. Configurar adaptadores LoRA
model = FastLanguageModel.get_peft_model(
    model,
    r = 16, # Rango LoRA
    target_modules = ["q_proj", "k_proj", "v_proj", "o_proj", "gate_proj", "up_proj", "down_proj"],
    lora_alpha = 32,
    lora_dropout = 0, # Unsloth optimiza a 0
    bias = "none",
)

# 3. Formateo de datos
alpaca_prompt = """<start_of_turn>user
{}

TEXTO:
{}<end_of_turn>
<start_of_turn>model
{}<end_of_turn>"""

def format_prompts(batch):
    texts = []
    for inst, inp, outp in zip(batch['instruction'], batch['input'], batch['output']):
        text = alpaca_prompt.format(inst, inp, outp)
        texts.append(text)
    return {"text": texts}

dataset = load_dataset("json", data_files="kardia_dataset.jsonl", split="train")
dataset = dataset.map(format_prompts, batched=True)

# 4. Hiperparámetros calculados para RTX 3080 Ti (12 GB VRAM)
trainer = SFTTrainer(
    model = model,
    train_dataset = dataset,
    dataset_text_field = "text",
    max_seq_length = max_seq_length,
    args = TrainingArguments(
        per_device_train_batch_size = 4, # Con 1.5B consume ~6.5 GB VRAM
        gradient_accumulation_steps = 4, # Batch virtual efectivo = 16
        warmup_steps = 20,
        num_train_epochs = 3,
        learning_rate = 2e-4,
        fp16 = not torch.cuda.is_bf16_supported(),
        bf16 = torch.cuda.is_bf16_supported(),
        logging_steps = 10,
        output_dir = "kardia-lora-output",
        save_strategy = "epoch",
        optim = "adamw_8bit" # Optimiza el consumo de VRAM
    ),
)

# 5. Ejecutar entrenamiento
trainer.train()

# 6. Guardar adaptadores LoRA
model.save_pretrained("kardia-qwen-1.5b-lora")
tokenizer.save_pretrained("kardia-qwen-1.5b-lora")
print("¡Entrenamiento LoRA completado exitosamente!")
```

---

### Fase 4: Fusión (Merge) y Conversión a Formato Móvil (`.task` / `.bin`)

Una vez entrenado el LoRA, debemos fusionarlo con el modelo original para tener un modelo completo y luego cuantizarlo para LiteRT-LM.

#### 4.1. Fusión de pesos (Merge)
```python
# Cargar modelo base + LoRA y fusionar en FP16
from peft import PeftModel
from transformers import AutoModelForCausalLM, AutoTokenizer

base_model = AutoModelForCausalLM.from_pretrained(
    "Qwen/Qwen2.5-1.5B-Instruct",
    torch_dtype=torch.float16,
    device_map="auto"
)
model = PeftModel.from_pretrained(base_model, "kardia-qwen-1.5b-lora")
merged_model = model.merge_and_unload()

# Guardar modelo completo fusionado
merged_model.save_pretrained("kardia-qwen-1.5b-merged")
tokenizer = AutoTokenizer.from_pretrained("Qwen/Qwen2.5-1.5B-Instruct")
tokenizer.save_pretrained("kardia-qwen-1.5b-merged")
```

#### 4.2. Conversión a LiteRT-LM / MediaPipe GenAI
Google provee la herramienta de empaquetado para convertir checkpoints de PyTorch/Hugging Face en el bundle `.task` (que incluye el modelo cuantizado en int4 + el tokenizador SentencePiece/BPE y metadatos):

```bash
# Instalar herramienta oficial de conversión
pip install mediapipe

# Conversión y cuantización int4
python -m mediapipe.tasks.python.genai.bundler \
    --source_model_dir=./kardia-qwen-1.5b-merged \
    --output_filename=./kardia-qwen-1.5b-q4.task \
    --quantization_type=int4
```

---

### Fase 5: Despliegue Over-The-Air (OTA) desde GitHub (Imanolpc/Kardia)

En Kardia, toda la arquitectura remota está centralizada en tu GitHub:

```mermaid
flowchart LR
    A["Tu GitHub Repo<br>(Imanolpc/Kardia)"] -->|1. Lee catálogo| B["App Móvil<br>(ModelCatalogRepository)"]
    C["GitHub Releases<br>(v1.0-models / Assets)"] -->|2. Descarga binarios .bin/.task| D["Almacenamiento Local<br>(filesDir/llm)"]
```

#### 5.1. Cómo funciona la descarga desde GitHub
1. **El Catálogo (`models.json`):**
   * Se lee directamente desde la rama principal en tu GitHub:  
     `https://raw.githubusercontent.com/Imanolpc/Kardia/main/models.json` (configurado en `ModelCatalogRepository.kt`).
   * Cualquier cambio que hagas en `models.json` en tu repositorio se refleja automáticamente en todos los usuarios de la app sin tener que recompilar la APK.

2. **Los Binarios de los Modelos (GitHub Releases):**
   * Git normal bloquea commits con archivos superiores a 100 MB.
   * Sin embargo, **GitHub Releases** permite adjuntar archivos binarios (assets) de **hasta 2.0 GB por archivo**, completamente gratis, con CDN global ultrarrápido y sin límites de ancho de banda como Git LFS.
   * Como nuestros modelos cuantizados pesan entre **267 MB y 1.15 GB**, caben holgadamente dentro del límite de 2 GB de GitHub Releases.

#### 5.2. Pasos para publicar un modelo afinado en tu GitHub
1. En tu repositorio `https://github.com/Imanolpc/Kardia`, ve a **Releases** y crea un nuevo Release (ejemplo: tag `v1.0-models`).
2. Sube como Asset el archivo compilado: `qwen-2.5-1.5b-it-cpu-int4.bin` o `kardia-qwen-1.5b-q4.task`.
3. Copia el enlace directo que genera GitHub:
   ```text
   https://github.com/Imanolpc/Kardia/releases/download/v1.0-models/qwen-2.5-1.5b-it-cpu-int4.bin
   ```
4. Actualiza `models.json` en el repositorio apuntando a esa URL:
   ```json
   {
     "id": "qwen-2.5-1.5b-it-int4",
     "name": "Qwen 2.5 1.5B IT (Kardia Finetuned)",
     "description": "Modelo propio afinado en local para generación ultra-estricta de flashcards de Anki.",
     "filename": "qwen-2.5-1.5b-it-cpu-int4.bin",
     "downloadUrl": "https://github.com/Imanolpc/Kardia/releases/download/v1.0-models/qwen-2.5-1.5b-it-cpu-int4.bin",
     "sizeBytes": 1150000000,
     "recommendedRamMb": 4096
   }
   ```
5. `LocalLLMManager.kt` en la app utiliza `OkHttpClient`, que gestiona de forma transparente la redirección HTTP 302 que realiza GitHub hacia su CDN de descargas (`objects.githubusercontent.com`), guardando el modelo directamente en el almacenamiento privado del teléfono.
