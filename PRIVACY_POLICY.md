# Política de Privacidad de Kardia

**Última actualización:** 14 de septiembre de 2026

Bienvenido a **Kardia**. Esta Política de Privacidad describe cómo recopilamos, usamos y protegemos la información de los usuarios al utilizar nuestra aplicación móvil para Android.

---

## 1. Compromiso con la Privacidad y Procesamiento Local de IA
La privacidad de tus datos de estudio es nuestra prioridad. **Kardia** está diseñada bajo el principio de privacidad por diseño (*Privacy by Design*):

- **Procesamiento de Inteligencia Artificial 100% Local:** Todo el análisis de texto, procesamiento de documentos PDF y generación de flashcards mediante modelos de lenguaje (como Gemma) se ejecuta directamente en el chip de tu dispositivo utilizando aceleración por hardware local (MediaPipe / LiteRT).
- **Tus apuntes y documentos no salen de tu teléfono:** Ninguno de los textos, notas, PDFs o tarjetas generadas se envía a servidores externos ni se utiliza para entrenar modelos de terceros.

---

## 2. Información que Recopilamos y Servicios de Terceros

Kardia no vende ni comercializa ningún tipo de dato personal. No obstante, para el funcionamiento de determinadas características auxiliares, la aplicación interactúa con los siguientes servicios:

### a) Publicidad (Google AdMob)
La aplicación integra el SDK de Google Mobile Ads (AdMob) para mostrar anuncios de banner durante el proceso de generación:
- Google AdMob puede recopilar de forma automática identificadores de publicidad del dispositivo (`AD_ID`), dirección IP, datos generales de red y estadísticas de interacción con los anuncios para ofrecer anuncios relevantes y prevenir el fraude.
- Puedes consultar la política de privacidad de Google en: [https://policies.google.com/privacy](https://policies.google.com/privacy).

### b) Autenticación y Cuentas (Google / Firebase)
Si decides iniciar sesión a través de tu cuenta de Google:
- Recibimos información básica del perfil (nombre y dirección de correo electrónico) proporcionada de forma segura a través de Firebase Authentication y Google Identity Services para autenticar tu sesión.
- Esta información se utiliza exclusivamente para la gestión de tu sesión de usuario.

### c) Integración con AnkiDroid
Kardia permite exportar y sincronizar tus tarjetas de estudio con la aplicación **AnkiDroid**:
- Esta interacción se realiza de forma totalmente local en el dispositivo a través de la API oficial de AnkiDroid (`ContentProvider`) tras solicitar el permiso explícito del usuario (`READ_WRITE_DATABASE`).
- Kardia no accede a ningún otro dato de tu teléfono ajeno a las tarjetas y mazos de estudio.

---

## 3. Almacenamiento Local de Datos
Todas tus colecciones, mazos de flashcards y registros de repaso espaciado se almacenan en una base de datos local SQLite (Room) en el almacenamiento privado de la aplicación en tu dispositivo. Puedes eliminar estos datos en cualquier momento borrando los datos de la aplicación o desinstalándola.

---

## 4. Permisos Solicitados
- **INTERNET y ACCESS_NETWORK_STATE:** Necesario para la descarga puntual de modelos de IA (OTA), la autenticación de usuario y la carga de anuncios de AdMob.
- **Permiso de base de datos de AnkiDroid:** Requerido únicamente si el usuario desea añadir tarjetas directamente a su colección de AnkiDroid.

---

## 5. Privacidad de Menores
Kardia no está dirigida a menores de 13 años y no recopila de forma intencionada información personal identificable de niños.

---

## 6. Modificaciones a esta Política
Nos reservamos el derecho de actualizar esta Política de Privacidad para adaptarla a futuras novedades de la aplicación o cambios regulatorios. Cualquier cambio será publicado en este mismo enlace con la fecha de actualización correspondiente.

---

## 7. Contacto
Si tienes dudas, preguntas o solicitudes sobre esta Política de Privacidad o el tratamiento de tus datos, puedes ponerte en contacto con nosotros a través del correo de soporte habilitado en la ficha de Google Play Store.
