# Sistema de Legalizaciones con Firma Digital

Aplicación Java para gestionar los trámites de Legalización Académica y descuento del 50% en diplomados del Vicerrectorado de la UAGRM.

El sistema utiliza PostgreSQL como persistencia y correo electrónico POP3/SMTP como interfaz de operación. Recibe comandos por asunto de correo, procesa adjuntos PDF y responde a los remitentes con resultados y archivos generados.

## Requisitos

- Java 25
- Apache Maven 3.10 o superior
- PostgreSQL 13 o superior
- PostgreSQL client `psql` (incluido con PostgreSQL)
- Cuenta de correo con acceso POP3 y SMTP
- Certificado digital `.p12` o `.pfx` únicamente para la firma digital

No es necesario instalar las dependencias Java manualmente: Maven las descarga y las gestiona desde `pom.xml`.

## Arquitectura

La estructura principal sigue una separación por responsabilidades:

```text
src/main/java/org/example/
├── dato/          Acceso a PostgreSQL y entidades
├── negocio/       Reglas de negocio y casos de uso
├── presentation/  Comandos de correo y control de permisos
├── services/      Base de datos, POP3, SMTP, PDF y firma
├── utils/         Configuración compartida y utilidades
└── Main.java      Ciclo de revisión de correo y tareas programadas
```

La interfaz principal es el asunto del correo. El formato general es:

```text
COMANDO[parametro1, parametro2, ...]
```

Por ejemplo:

```text
LISUSUARIO[]
BUSUSUARIO[1]
REGDOCTRAMITE["LEG-2026-000001", 1, 3, 0, true]
```

Al recibir un correo, el sistema identifica al remitente por su dirección registrada, valida sus permisos y ejecuta el comando correspondiente. Envía la respuesta por correo. El comando `HELP[]` muestra los comandos disponibles para el correo identificado.

## Instalación nueva

### 1. Crear la base de datos

Ejecute una sesión de `psql` con un usuario autorizado:

```powershell
psql -U postgres
```

Dentro de `psql`:

```sql
CREATE DATABASE db_legalizaciones ENCODING 'UTF8';
\c db_legalizaciones
ALTER DATABASE db_legalizaciones SET timezone TO 'America/La_Paz';
\i 'C:/ruta/al/proyecto/01_esquema_legalizaciones.sql'
\i 'C:/ruta/al/proyecto/02_datos_prueba.sql'
```

Si usa rutas de Windows con espacios o caracteres especiales, prefiera ejecutar los archivos desde la raíz del proyecto en una consola de PowerShell:

```powershell
psql -U postgres -d db_legalizaciones -f ".\01_esquema_legalizaciones.sql"
psql -U postgres -d db_legalizaciones -f ".\02_datos_prueba.sql"
```

`02_datos_prueba.sql` carga los casos prácticos y usuarios de demostración. La contraseña de prueba de los usuarios es `123456`.

Para una instalación vacía de producción puede omitir `02_datos_prueba.sql`.

### 2. Configurar la aplicación

Copie el archivo de ejemplo:

```powershell
Copy-Item .\src\main\resources\config.example.properties .\src\main\resources\config.properties
```

Complete `config.properties`:

```properties
db.url=jdbc:postgresql://localhost:5432/db_legalizaciones?stringtype=unspecified
db.user=USUARIO_DB
db.password=PASSWORD_DB

smtp.host=localhost
smtp.port=25
smtp.email=legalizaciones@ejemplo.com
smtp.user=legalizaciones@ejemplo.com

pop3.host=localhost
pop3.port=110
pop3.user=legalizaciones@ejemplo.com
pop3.password=PASSWORD_CORREO

almacen.dir=almacen
sla.intervalo.minutos=5
notificaciones.correo=false
```

Notas:

- `db.url` debe incluir `stringtype=unspecified` para enviar correctamente los ENUM desde JDBC.
- `almacen.dir` es relativo al directorio desde el cual se ejecuta la aplicación.
- `notificaciones.correo=true` permite enviar notificaciones; `false` las conserva solo en el sistema.
- `config.properties` está excluido de Git por contener credenciales locales.

No haga commit de contraseñas, certificados, claves privadas ni archivos dentro de `almacen/`.

### 3. Compilar

Desde la raíz del proyecto:

```powershell
mvn clean package
```

### 4. Ejecutar

```powershell
java -cp "target/classes;target/lib/*" org.example.Main
```

El servicio revisa el buzón POP3 cada 15 segundos, ejecuta tareas SLA y delegaciones vencidas según `sla.intervalo.minutos`, y registra la actividad en la consola.

Para detenerlo, use `Ctrl+C`.

## Actualización de una base existente

Las migraciones deben ejecutarse una sola vez y en orden:

```powershell
psql -U postgres -d db_legalizaciones -f ".\sql\03_migracion_notificacion_enviada.sql"
psql -U postgres -d db_legalizaciones -f ".\sql\04_migracion_roles.sql"
psql -U postgres -d db_legalizaciones -f ".\sql\05_migracion_qr_verificacion.sql"
psql -U postgres -d db_legalizaciones -f ".\sql\06_migracion_anulacion_entrega.sql"
```

Estas migraciones son para bases creadas antes de los cambios correspondientes. En una base creada con `01_esquema_legalizaciones.sql`, las migraciones ya están incorporadas y no deben ejecutarse.

Antes de actualizar una base real, haga un respaldo:

```powershell
pg_dump -U postgres -d db_legalizaciones -f "db_legalizaciones_antes_actualizacion.sql"
```

## Prueba rápida

Después de configurar correo y base de datos:

1. Envíe un correo con asunto `HELP[]` al `smtp.email` configurado.
2. Confirme que el remitente aparece registrado en `usuario` para ver los permisos de su rol.
3. Pruebe `LISUSUARIO[]` desde el correo de un usuario permitido.
4. Revise en consola los errores de POP3/SMTP y en PostgreSQL las tablas de trámites y bitácora.

El sistema elimina el correo POP3 después de procesarlo. Use una cuenta dedicada o un buzón de pruebas para evitar pérdida de mensajes reales.

## Casos de uso principales

- CU1: usuarios, facultades, carreras y cargos institucionales.
- CU2: delegaciones de autoridad y sucesión estatutaria.
- CU3: trámites, documentos, valorados, requisitos y expedientes.
- CU4: estados, observaciones, guía procesal y bitácora inmutable.
- CU5: bandeja, previsualización y firma digital consolidada/remota.
- CU6: certificados oficiales, QR, seguimiento y anulaciones.
- CU7: SLA de 72 horas hábiles y notificaciones.
- CU8: reportes y estadísticas.

La sintaxis completa de todos los comandos está disponible enviando `HELP[]` por correo.

## Base de datos y seguridad

- Defina roles, usuarios y contraseñas PostgreSQL con permisos mínimos.
- El esquema usa ENUM, funciones, vistas, triggers y una bitácora encadenada con hash.
- Las operaciones deben preservar `set_config('app.usuario_id', ...)` para que las auditorías identifiquen al usuario.
- No modifique directamente las columnas que usa la bitácora: debe ser inmutable.
- Restringa los certificados `.p12/.pfx`, las claves privadas y la carpeta `almacen/`.
- La red para PostgreSQL, POP3 y SMTP debe limitarse a servicios institucionales autorizados.

## Desarrollo

No hay pruebas unitarias configuradas actualmente. Para validar cambios:

```powershell
mvn clean package
```

Luego siga el flujo manual indicado en “Prueba rápida”.

Convenciones recomendadas para contribuciones:

- Mantenga la separación entre `presentation`, `negocio`, `dato` y `services`.
- Registre toda acción significativa en los triggers o funciones de bitácora correspondientes.
- Valide parámetros antes de construir consultas o archivos.
- Agregue permisos de rol en `Permisos` y el comando en `Route`.
- Agregue el texto de ayuda en `Help` para mantener el catálogo sincronizado.
- No agregue credenciales reales ni datos personales a ejemplos, fixtures o commits.
- Actualice este README cuando cambien los pasos de instalación, configuración o ejecución.

## Archivos relevantes

- [`01_esquema_legalizaciones.sql`](01_esquema_legalizaciones.sql): esquema completo.
- [`02_datos_prueba.sql`](02_datos_prueba.sql): datos de demostración.
- [`sql/`](sql/): migraciones históricas.
- [`pom.xml`](pom.xml): dependencias y configuración Maven.
- [`config.example.properties`](src/main/resources/config.example.properties): plantilla de configuración.
- [`docs/`](docs/): anexos, formularios y imágenes operativas.
