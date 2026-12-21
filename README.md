# Plata

Finanzas personales que se anotan solas. Pagas con tu banco, llega la notificación y Plata registra el gasto con su categoría. Todo en el teléfono: sin cuentas, y sin claves del banco. Internet se usa para buscar actualizaciones y, solo si los enciendes, para Gemini y la copia privada en la nube.

## Qué hace
- **Detección automática**: lee las notificaciones de Bancolombia, Nequi, Daviplata, Davivienda, Nu, BBVA, Banco de Bogotá, Occidente, Popular, AV Villas, Colpatria, Itaú, Falabella, Lulo, RappiPay, Movii, dale!, Bre-B y los SMS del banco (QR, tarjeta, transferencias, ingresos). Ignora códigos de verificación y compras rechazadas, y no duplica cuando avisan la app y el SMS a la vez.
- **Registro inteligente**: escribe o pega varios a la vez («almuerzo 18k, uber 12.500 ayer, + salario 2,5M»), dicta por voz o toma foto del recibo (OCR en el teléfono). También acepta textos compartidos desde otras apps.
- **Seguro para gastar**: cuánto puedes gastar hoy según tu presupuesto, lo que llevas y los pagos programados que faltan.
- **Plan**: presupuesto por ciclo (día de corte configurable), topes por categoría, pagos programados (con detección de suscripciones) y metas de ahorro.
- **Estadísticas**: dona por categoría, gasto día a día, últimos 6 ciclos, gasto hormiga, comercios y bancos.
- **Buscar** con filtros por periodo, estado, tipo, recurrentes y categorías.
- **Asistente local**: responde con tus números («¿puedo gastar $80.000 hoy?», «¿cuánto gasté en restaurantes los últimos 3 meses?»).
- Widget, botón de ajustes rápidos, accesos directos, ocultar montos, bloqueo con huella, tema claro/oscuro, exportar CSV/JSON e importar.

## Conectar con Claude (opcional, apagado)
En Ajustes → Conectar con Claude. Plata crea una clave que no sale del teléfono salvo para identificarse por HTTPS y sube una copia a una base privada en Neon (`nube/index.mjs`). Esa función solo escribe o borra: nunca devuelve datos, y rechaza teléfonos sin autorizar.

## Firma
La llave no está en el repositorio. El APK se publica solo si existen los secretos `PLATA_KEYSTORE` (keystore en base64) y `PLATA_KEYSTORE_PASSWORD`.

## Consumo
Sin servicios en segundo plano ni alarmas: Android despierta el lector solo cuando llega una notificación y un filtro de pocos microsegundos descarta las que no traen un monto. Base de datos SQLite del sistema, sin Room ni librerías de red.

El APK se compila en GitHub Actions y queda en Releases. Las capturas de cada compilación están en la rama `capturas`.
