# GUÍA TÉCNICA: MODELOS ON-DEVICE Y FINE-TUNING LOCAL (KARDIA)

**Proyecto:** Kardia — Generador de Flashcards para Anki (100% On-Device)  
**Motor de Inferencia Móvil:** Google LiteRT-LM / MediaPipe GenAI SDK (`.task`, `.bin`, `.litertlm`)  
**Hardware de Entrenamiento Local:** NVIDIA GeForce RTX 3080 Ti (12 GB GDDR6X VRAM)  
**Fecha:** Octubre 2026  

---

## 1. Arquitectura del Motor On-Device de Kardia

* **Dispositivos Objetivo:** Smartphones Android (desde 3 GB hasta 8 GB de RAM física, Android 8.0+).
* **Dependencia Oficial:** `com.google.mediapipe:tasks-genai:0.10.27` (LiteRT-LM SDK para Android).
* **Formatos de Modelo Compatibles:** `.task`, `.bin`, `.litertlm` (cuantizados a 4 bits / int4).
* **Gestión de Memoria:** *Scoped Execution* (el modelo solo se instancia en RAM nativa durante la inferencia y se destruye con `close()` y `System.gc()` inmediatamente después de redactar las tarjetas).
* **Distribución Over-The-Air (OTA):**
  * El catálogo remoto se sincroniza desde:  
    `https://raw.githubusercontent.com/Imanolpc/Kardia/main/models.json`
  * Los binarios de los modelos se descargan directamente desde los **Assets de GitHub Releases** (`https://github.com/Imanolpc/Kardia/releases/download/...`).

---

## 2. Catálogo de los 4 Modelos On-Device

| Modelo | Tamaño Descarga | RAM Recomendada | Perfil Objetivo | Rol en Kardia |
| :--- | :--- | :--- | :--- | :--- |
| **Qwen 2.5 1.5B IT** | **~1.49 GB** | 4.096 MB (4 GB) | Gama Media *(Predeterminado)* | **Máxima precisión en español.** Comprensión lectora profunda y respeto absoluto al formato de respuestas cortas (1 a 4 palabras). |
| **Gemma 3 1B IT** | **~750 MB** | 3.072 MB (3 GB) | Estándar Google | **Nativo de Google.** Optimizado para el grafo de ejecución de LiteRT; balance perfecto entre temperatura y velocidad de CPU/NPU. |
| **Llama 3.2 1B IT** | **~720 MB** | 3.072 MB (3 GB) | Ligero / Edge AI | **Optimización móvil de Meta.** Muy bajo consumo energético y excelente seguimiento de instrucciones para bloques largos de apuntes. |
| **SmolLM2 360M IT** | **~280 MB** | 2.048 MB (2 GB) | Gama Baja / Entrada | **Ultra Rápido.** Descarga en segundos; permite ejecutar Kardia en terminales modestos sin riesgo de congelamiento. |

---

## 3. Especificaciones del Hardware Local (RTX 3080 Ti)

* **VRAM:** 12 GB GDDR6X (ancho de banda de 912 GB/s).
* **Cómputo:** 10.240 CUDA Cores, 320 Tensor Cores (Ampere, aceleración nativa FP16 y BF16).
* **Técnica de Afinamiento:** **QLoRA** (modelo base cuantizado a 4 bits + adaptadores LoRA entrenados en 16 bits).
* **Consumo de Memoria:**
  * Modelos de 1B a 1.5B en QLoRA: **~4.5 GB a 6.5 GB de VRAM** (sobran más de 5 GB para contexto largo de 2048 tokens y batch virtual de 16).
* **Tiempo Estimado de Entrenamiento:** **20 a 40 minutos** para 5.000 ejemplos (3 épocas).

---

## 4. Flujo de Trabajo (Roadmap de Fine-Tuning)

```mermaid
flowchart LR
    A["1. Dataset Curado<br>(JSONL Alpaca)"] --> B["2. QLoRA en 3080 Ti<br>(Unsloth / PyTorch)"]
    B --> C["3. Fusión de Pesos<br>(merge_and_unload)"]
    C --> D["4. Cuantización int4<br>(MediaPipe / LiteRT Bundler)"]
    D --> E["5. GitHub Release<br>(Asset + models.json)"]
```

---

### Fase 1: Preparación y Filtrado del Dataset

El modelo afinado para Kardia debe aprender **una sola tarea especializada**: extraer una pregunta directa (`Q:`) y una respuesta concisa de **1 a 4 palabras estrictas** (`A:`).

#### 1. Formato del archivo de datos (`kardia_train.jsonl`):
```json
{"instruction": "Lee este texto y extrae 1 pregunta directa de estudio con su respuesta corta (1 a 4 palabras).", "input": "El río Amazonas es el más caudaloso del planeta y discurre principalmente por Brasil y Perú.", "output": "Q: ¿Cuál es el río más caudaloso del mundo?\nA: Río Amazonas"}
```

#### 2. Script de saneado y filtrado estricto (`filter_dataset.py`):
```python
import json

def validate_sample(context: str, output: str) -> bool:
    if "Q:" not in output or "\nA:" not in output:
        return False
    
    parts = output.split("\nA:")
    question = parts[0].replace("Q:", "").strip()
    answer = parts[1].strip()

    words = answer.split()
    # Regla dura de Kardia: respuesta entre 1 y 4 palabras
    if len(words) < 1 or len(words) > 4:
        return False

    # Evitar alucinaciones: la respuesta debe figurar en el texto fuente
    if answer.lower() not in context.lower():
        return False

    return True

clean_data = []
with open("raw_dataset.jsonl", "r", encoding="utf-8") as f:
    for line in f:
        item = json.loads(line)
        if validate_sample(item["input"], item["output"]):
            clean_data.append(item)

with open("kardia_train.jsonl", "w", encoding="utf-8") as f:
    for item in clean_data:
        f.write(json.dumps(item, ensure_ascii=False) + "\n")

print(f"Dataset filtrado con éxito: {len(clean_data)} ejemplos válidos.")
```

---

### Fase 2: Configuración del Entorno de Entrenamiento

En tu PC con la RTX 3080 Ti (Windows 11 con WSL2 o Python nativo):

```bash
# 1. Crear entorno virtual
conda create -n kardia-train python=3.10 -y
conda activate kardia-train

# 2. PyTorch con aceleración CUDA 12.1+
pip install torch torchvision torchaudio --index-url https://download.pytorch.org/whl/cu121

# 3. Unsloth (acelera el entrenamiento x2 y reduce un 70% la VRAM)
pip install "unsloth[colab-new] @ git+https://github.com/unslothai/unsloth.git"
pip install --no-deps trl peft accelerate bitsandbytes
```

---

### Fase 3: Script de Entrenamiento QLoRA (`train_kardia.py`)

```python
import torch
from unsloth import FastLanguageModel
from datasets import load_dataset
from trl import SFTTrainer
from transformers import TrainingArguments

max_seq_length = 2048
model_name = "Qwen/Qwen2.5-1.5B-Instruct"

# 1. Cargar modelo base en 4 bits
model, tokenizer = FastLanguageModel.from_pretrained(
    model_name = model_name,
    max_seq_length = max_seq_length,
    load_in_4bit = True,
    dtype = torch.bfloat16 if torch.cuda.is_bf16_supported() else torch.float16,
)

# 2. Insertar adaptadores LoRA
model = FastLanguageModel.get_peft_model(
    model,
    r = 16,
    target_modules = ["q_proj", "k_proj", "v_proj", "o_proj", "gate_proj", "up_proj", "down_proj"],
    lora_alpha = 32,
    lora_dropout = 0,
    bias = "none",
)

# 3. Plantilla de entrenamiento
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

dataset = load_dataset("json", data_files="kardia_train.jsonl", split="train")
dataset = dataset.map(format_prompts, batched=True)

# 4. Hiperparámetros optimizados para RTX 3080 Ti (12 GB VRAM)
trainer = SFTTrainer(
    model = model,
    train_dataset = dataset,
    dataset_text_field = "text",
    max_seq_length = max_seq_length,
    args = TrainingArguments(
        per_device_train_batch_size = 4,
        gradient_accumulation_steps = 4, # Batch efectivo = 16
        warmup_steps = 20,
        num_train_epochs = 3,
        learning_rate = 2e-4,
        bf16 = torch.cuda.is_bf16_supported(),
        fp16 = not torch.cuda.is_bf16_supported(),
        logging_steps = 10,
        output_dir = "kardia_lora_output",
        optim = "adamw_8bit"
    ),
)

trainer.train()

# 5. Guardar adaptadores LoRA
model.save_pretrained("kardia_lora_adapters")
tokenizer.save_pretrained("kardia_lora_adapters")
print("¡Entrenamiento LoRA completado con éxito!")
```

---

### Fase 4: Fusión y Exportación a Formato LiteRT Móvil

#### 1. Fusión de LoRA con el modelo base (`merge.py`):
```python
from peft import PeftModel
from transformers import AutoModelForCausalLM, AutoTokenizer
import torch

base_model = AutoModelForCausalLM.from_pretrained(
    "Qwen/Qwen2.5-1.5B-Instruct",
    torch_dtype=torch.float16,
    device_map="auto"
)
model = PeftModel.from_pretrained(base_model, "kardia_lora_adapters")
merged_model = model.merge_and_unload()

merged_model.save_pretrained("./kardia_merged")
tokenizer = AutoTokenizer.from_pretrained("Qwen/Qwen2.5-1.5B-Instruct")
tokenizer.save_pretrained("./kardia_merged")
print("Modelo fusionado guardado en ./kardia_merged")
```

#### 2. Conversión a `.task` en int4 (MediaPipe Bundler):
```bash
pip install mediapipe

python -m mediapipe.tasks.python.genai.bundler \
    --source_model_dir=./kardia_merged \
    --output_filename=./kardia-qwen-1.5b-q4.task \
    --quantization_type=int4
```

---

### Fase 5: Despliegue Over-The-Air (OTA) vía GitHub Releases

1. Entra a tu repositorio: **`https://github.com/Imanolpc/Kardia/releases`**
2. Crea una nueva Release (etiqueta: `v1.0-models`).
3. Arrastra y sube el archivo generado: `kardia-qwen-1.5b-q4.task`.
4. Copia la URL de descarga directa generada por GitHub:
   ```text
   https://github.com/Imanolpc/Kardia/releases/download/v1.0-models/kardia-qwen-1.5b-q4.task
   ```
5. Actualiza [`models.json`](file:///c:/Users/imano/Proyectos%20Party/Kardia/models.json) en tu repositorio:
   ```json
   {
     "id": "qwen-2.5-1.5b-it-int4",
     "name": "Qwen 2.5 1.5B IT (Kardia Finetuned)",
     "description": "Modelo propio afinado en local para generación ultra-estricta de flashcards de Anki.",
     "filename": "kardia-qwen-1.5b-q4.task",
     "downloadUrl": "https://github.com/Imanolpc/Kardia/releases/download/v1.0-models/kardia-qwen-1.5b-q4.task",
     "sizeBytes": 1150000000,
     "recommendedRamMb": 4096
   }
   ```
6. Al hacer `git push`, la aplicación de todos los usuarios detectará la actualización y descargará el nuevo modelo afinado de forma transparente.

---

## 5. Prompt de Inicio Rápido (Para una Nueva Sesión)

Copia y pega este texto exacto al iniciar tu próxima sesión de desarrollo:

> *"Hola, quiero comenzar el fine-tuning local de un modelo para Kardia en mi equipo con una NVIDIA RTX 3080 Ti (12 GB VRAM) siguiendo la guía técnica en `docs/GUIA_TECNICA_FINETUNING_LOCAL.md`. Vamos a afinar Qwen 2.5 1.5B para la extracción de flashcards (Q: / A: de 1 a 4 palabras). Empecemos por la Fase 1: preparación y filtrado del dataset."*
