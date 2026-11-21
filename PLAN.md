# Plan Técnico y Arquitectura — Sistema Cliente-Servidor Multihilo de Gestión de Vacunas Pediátricas

> **Estado:** Fase de Planeación (Arquitectura y Diseño). **No se han creado archivos fuente todavía.**  
> **Entorno verificado:** Arch Linux / CachyOS (Hyprland / Wayland) · **OpenJDK 27.0.1.1** (`java-27-openjdk`) · **Apache Maven 3.10.0** · **Docker 29.10.0 / Compose 5.8.0**.  
> **Base funcional auditada:** `../Práctica de base/main.cpp`, `../Práctica de base/pacientes.txt` (15 registros reales), `../Práctica de base/grafos_dependencias_ascii.txt` y `Requisitos del Proyecto - Arquitectura Cliente-Servidor.pdf`.

---

## 1. Resumen Ejecutivo y Decisiones Arquitectónicas

El sistema evoluciona la aplicación monolítica en C++ hacia una **arquitectura Cliente-Servidor distribuida, centralizada y concurrente en Java 27** sobre **Sockets TCP**:

| Eje | Decisión Técnica | Justificación |
|---|---|---|
| **Topología** | 1 Servidor Central (`server`) + N Clientes simultáneos (locales, LAN o Docker) | Cumple estrictamente el modelo centralizado; `pacientes.txt` reside y se persiste únicamente en el servidor. |
| **Hilos por cliente** | 1 hilo de plataforma dedicado (`client-handler-<id>`) por `Socket` aceptado + `Semaphore` de admisión | Aislamiento total por cliente, trazabilidad directa en logs/metadatos y prevención de agotamiento de hilos. |
| **Paralelismo interno** | `ExecutorService` fijo de hilos trabajadores (`worker-pool-1..N`, `N >= 4`) con particionamiento obligatorio `K >= 2` por operación | Garantiza **≥ 2 hilos simultáneos reales** incluso sobre datasets pequeños (15 pacientes) y paralelismo `COBEGIN-COEND`. |
| **Sincronización** | `ReentrantReadWriteLock(true)` (justo) unificado para memoria + archivo `pacientes.txt`, escritura atómica (`tmp` + `fsync` + `ATOMIC_MOVE`), monitor por socket y contadores `Atomic*` | Cero condiciones de carrera, cero lecturas sucias, prevención de inanición de escritores e imposibilidad estructural de deadlocks. |
| **Protocolo TCP** | **NDJSON** (JSON por línea delimitado por `\n`, UTF-8) con `requestId` y `sequence` + bloque `meta` de hilos usados | Legible en red (`nc`/Wireshark), sin vulnerabilidades de `ObjectInputStream`, garantiza retorno ordenado y prueba visual de concurrencia. |
| **Interfaces Cliente** | `client-core` desacoplado + **GUI (Swing + FlatLaf 3.8)** + **TUI (Lanterna 3.1.5)** con **Catppuccin Mocha (Dark)** y **Catppuccin Latte (Light)** conmutables en tiempo de ejecución | Estética moderna, ligera para abrir múltiples terminales TUI y experiencia tipo dashboard en GUI compatible con Hyprland/Wayland. |

---

## 2. Estructura de Directorios Maven Multi-Módulo (OpenJDK 27)

### 2.1 Árbol del Proyecto

```text
Proyecto Final/
├── pom.xml                                  # Parent POM (gestión de versiones, plugins, release 27)
├── PLAN.md                                  # Este documento de arquitectura y roadmap
├── docker-compose.yml                       # Simulación multi-máquina en red bridge (server + maq2 + maq3)
├── docker/
│   ├── Dockerfile.server                    # Imagen servidor central (JDK 27 + volumen /app/data)
│   └── Dockerfile.client-tui                # Imagen cliente TUI ligero para pruebas multi-host
├── scripts/
│   ├── run-server.sh                        # Arranca el servidor con parámetros host/puerto/datos
│   └── run-client.sh                        # Selector --tui | --gui (+ _JAVA_AWT_WM_NONREPARENTING=1 en Wayland)
├── common/                                  # [Módulo 1] Dominio inmutable, validadores y protocolo NDJSON
│   ├── pom.xml
│   └── src/
│       ├── main/java/mx/edu/vacunas/common/
│       │   ├── model/
│       │   │   ├── Vacuna.java              # record inmutable (nombre, LocalDate)
│       │   │   ├── Paciente.java            # record inmutable + calcularEdad() + claveOrden()
│       │   │   └── TipoVacuna.java          # enum APLICADA, PROXIMA
│       │   ├── parser/
│       │   │   ├── FechaParser.java         # dd/MM/uuuu con ResolverStyle.STRICT
│       │   │   ├── PacienteFileParser.java  # Parser robusto con edge cases reales
│       │   │   ├── PacienteFileSerializer.java
│       │   │   └── ParseResult.java         # Pacientes válidos + advertencias por línea
│       │   ├── protocol/
│       │   │   ├── OperationType.java       # enum de operaciones soportadas
│       │   │   ├── RequestEnvelope.java     # Sobre de petición (requestId, sequence, op, payload)
│       │   │   ├── ResponseEnvelope.java    # Sobre de respuesta (status, meta, data)
│       │   │   ├── ExecutionMetadata.java   # clientHandlerThread, workerThreads, lockMode, durationMs
│       │   │   ├── ProtocolCodec.java       # ObjectMapper configurado (JSR-310) + NDJSON
│       │   │   └── dto/                     # DTOs tipados de petición y respuesta por operación
│       │   └── theme/
│       │       ├── ThemeMode.java           # enum MOCHA, LATTE
│       │       └── CatppuccinPalette.java   # Constantes hex oficiales compartidas GUI/TUI
│       └── test/java/mx/edu/vacunas/common/
│           ├── FechaParserTest.java
│           ├── PacienteFileParserTest.java
│           └── ProtocolCodecTest.java
├── server/                                  # [Módulo 2] Servidor central TCP, concurrencia y persistencia
│   ├── pom.xml
│   ├── data/
│   │   └── pacientes.txt                    # ÚNICA copia autoritativa (semilla desde Práctica de base)
│   └── src/
│       ├── main/java/mx/edu/vacunas/server/
│       │   ├── ServerMain.java              # CLI (--bind, --port, --data-file, --workers, --max-clients)
│       │   ├── VacunasServer.java           # ServerSocket + Semaphore + ciclo de aceptación + shutdown hook
│       │   ├── ClientHandler.java           # Hilo dedicado exclusivo por cliente + monitor de salida
│       │   ├── repository/
│       │   │   └── PacienteRepository.java  # ReentrantReadWriteLock(true) + persistencia atómica
│       │   ├── service/
│       │   │   ├── ParallelOperationEngine.java # Pool interno >=2 hilos, particionamiento y k-way merge
│       │   │   └── OperationDispatcher.java     # Enrutador de OperationType -> ResponseEnvelope
│       │   └── metrics/
│       │       └── ServerMetrics.java       # Contadores lock-free AtomicLong/AtomicInteger
│       └── test/java/mx/edu/vacunas/server/
│           ├── ParallelOperationEngineTest.java
│           └── ConcurrencyIntegrationTest.java  # Stress test multi-cliente real sobre localhost
├── client-core/                             # [Módulo 3] Cliente TCP desacoplado de la interfaz
│   ├── pom.xml
│   └── src/
│       ├── main/java/mx/edu/vacunas/client/core/
│       │   ├── ClientConfig.java            # Parseo de --tui, --gui, --host, --port, --theme, --name
│       │   ├── VacunasTcpClient.java        # Socket persistente, sequence FIFO y verificación de orden
│       │   ├── VacunasClientService.java    # Fachada tipada de alto nivel para todas las operaciones
│       │   └── ClientException.java
│       └── test/java/mx/edu/vacunas/client/core/
│           └── ClientConfigTest.java
├── client-tui/                              # [Módulo 4] Interfaz Terminal Moderna (Lanterna + Catppuccin)
│   ├── pom.xml
│   └── src/main/java/mx/edu/vacunas/client/tui/
│       ├── TuiMain.java                     # Entrypoint TUI (--host, --port, --theme)
│       ├── theme/
│       │   └── CatppuccinLanternaTheme.java # True-Color TextColor.RGB para Mocha y Latte
│       └── ui/
│           ├── MainTuiApp.java              # MultiWindowTextGUI + barra superior/telemetría + toggle tema
│           ├── PatientsPaginatedDialog.java # Op. 8 (5 en 5, detalle por paciente)
│           ├── AppliedByMonthDialog.java    # Op. 14 (filtro mes/año + tabla con edad exacta)
│           ├── CombinedParallelDialog.java  # COBEGIN-COEND (Op 8 + Op 14 lado a lado)
│           ├── SearchUpcomingDialog.java    # Próximas por mes / búsqueda global
│           └── WriteDialogs.java            # Alta paciente / registro vacuna (WriteLock)
└── client-gui/                              # [Módulo 5] Interfaz Gráfica Moderna (Swing + FlatLaf + Catppuccin)
    ├── pom.xml
    └── src/main/
        ├── java/mx/edu/vacunas/client/gui/
        │   ├── GuiMain.java                 # Entrypoint GUI
        │   ├── theme/
        │   │   ├── CatppuccinMochaLaf.java  # Subclase FlatDarkLaf
        │   │   ├── CatppuccinLatteLaf.java  # Subclase FlatLightLaf
        │   │   └── ThemeManager.java        # Cambio animado en vivo (FlatAnimatedLafChange)
        │   └── ui/
        │       ├── DashboardFrame.java      # Shell principal: header, sidebar, CardLayout, status bar
        │       ├── components/              # RoundedCardPanel, StatusPill, ThreadTelemetryBar, BadgeChip
        │       └── views/
        │           ├── Op8PatientsPanel.java
        │           ├── Op14MonthlyPanel.java
        │           ├── CombinedCobeginPanel.java
        │           ├── SearchUpcomingPanel.java
        │           └── WriteOperationsPanel.java
        └── resources/mx/edu/vacunas/client/gui/theme/
            ├── FlatLaf.properties           # Geometría compartida (arc, padding, tablas, scrollbars)
            ├── CatppuccinMochaLaf.properties
            └── CatppuccinLatteLaf.properties
```

> **Nota sobre selector unificado `--tui` / `--gui`:** Podemos incluir un módulo ligero opcional `client-launcher` o delegar desde `./scripts/run-client.sh` hacia `client-tui.jar` / `client-gui.jar`, manteniendo `client-tui.jar` 100% libre de dependencias Swing/FlatLaf en contenedores headless.

### 2.2 Dependencias y Plugins Verificados en Maven Central (Compatibles con OpenJDK 27)

Todas las versiones han sido verificadas activas (HTTP 200) en Maven Central (`repo1.maven.org`):

```xml
<properties>
    <maven.compiler.release>27</maven.compiler.release>
    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
    <jackson.version>2.23.0</jackson.version>
    <flatlaf.version>3.8</flatlaf.version>
    <lanterna.version>3.1.5</lanterna.version>
    <slf4j.version>2.0.17</slf4j.version>
    <junit.version>6.1.3</junit.version>
    <maven-compiler-plugin.version>3.16.0</maven-compiler-plugin.version>
    <maven-surefire-plugin.version>3.6.1</maven-surefire-plugin.version>
    <maven-shade-plugin.version>3.6.2</maven-shade-plugin.version>
</properties>
```

| Módulo | Dependencias Principales | Empaquetado |
|---|---|---|
| `common` | `jackson-databind:2.23.0`, `jackson-datatype-jsr310:2.23.0`, `slf4j-api:2.0.17` | JAR librería |
| `server` | `common`, `slf4j-simple:2.0.17` | Fat-JAR (`maven-shade-plugin:3.6.2`, `Main-Class: ServerMain`) |
| `client-core` | `common`, `slf4j-api:2.0.17` | JAR librería |
| `client-tui` | `client-core`, `lanterna:3.1.5`, `slf4j-simple:2.0.17` | Fat-JAR ligero (`Main-Class: TuiMain`) |
| `client-gui` | `client-core`, `flatlaf:3.8`, `flatlaf-extras:3.8`, `slf4j-simple:2.0.17` | Fat-JAR (`Main-Class: GuiMain`) |

> [!WARNING]
> **Pitfall conocido con `maven-shade-plugin` y FlatLaf:** Al empaquetar `client-gui` como fat-JAR, se debe configurar `ServicesResourceTransformer` y excluir `META-INF/*.SF`, `META-INF/*.DSA`, `META-INF/*.RSA` para evitar `SecurityException: Invalid signature file digest` y asegurar que FlatLaf cargue sus archivos `.properties` y recursos nativos correctamente.

---

## 3. Modelo de Dominio y Parser Robusto de `pacientes.txt`

### 3.1 Entidades Inmutables (Java 27 `record`)

La inmutabilidad total de las entidades elimina efectos secundarios cuando múltiples hilos trabajadores leen simultáneamente la misma colección:

```java
public record Vacuna(String nombre, LocalDate fecha) {
    public Vacuna {
        if (nombre == null || nombre.isBlank()) {
            throw new IllegalArgumentException("El nombre de la vacuna no puede estar vacío");
        }
        Objects.requireNonNull(fecha, "La fecha de la vacuna es obligatoria");
        nombre = nombre.trim();
    }
}

public record Paciente(
        String nombre,
        LocalDate fechaNacimiento,
        List<Vacuna> aplicadas,
        List<Vacuna> proximas) {

    public Paciente {
        if (nombre == null || nombre.isBlank()) {
            throw new IllegalArgumentException("El nombre del paciente no puede estar vacío");
        }
        Objects.requireNonNull(fechaNacimiento, "La fecha de nacimiento es obligatoria");
        nombre = nombre.trim();
        aplicadas = List.copyOf(aplicadas);
        proximas = List.copyOf(proximas);
    }

    public String claveOrden() {
        return nombre.toLowerCase(Locale.ROOT);
    }

    /**
     * Edad exacta cumplida a la fecha de referencia (equivalente al cálculo C++).
     * Si fechaReferencia es anterior al nacimiento, retorna 0 de forma segura.
     */
    public int calcularEdad(LocalDate fechaReferencia) {
        Objects.requireNonNull(fechaReferencia, "La fecha de referencia es obligatoria");
        if (fechaReferencia.isBefore(fechaNacimiento)) {
            return 0;
        }
        return Period.between(fechaNacimiento, fechaReferencia).getYears();
    }
}
```

### 3.2 Validación Estricta de Fechas (`FechaParser`)

- Patrón: `DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT)`.
- **Pitfall crítico de `java.time`:** Con `ResolverStyle.STRICT`, se debe usar **`uuuu`** (año) y **NO** `yyyy` (año de era); `yyyy` sin designador de era lanza `DateTimeParseException` en modo estricto.
- Valida automáticamente días por mes (30 vs 31) y reglas gregorianas de años bisiestos (`29/02/2024` válido; `29/02/2023`, `29/02/1900` y `31/04/2026` rechazados).

### 3.3 Edge Cases Reales Auditados en `pacientes.txt`

Al auditar las 15 líneas reales de `../Práctica de base/pacientes.txt` se identificaron **5 casos borde concretos** que el parser cubrirá explícitamente:

| # | Ejemplo real en `pacientes.txt` | Riesgo si se implementa ingenuamente | Solución exacta en `PacienteFileParser` |
|---|---|---|---|
| **1** | **Línea 10:** `Emilia Vargas Soto; 29/06/2020; influenza, 02/10/2026; ;` | Contiene **4 puntos y coma** (un `;` sobrante al final). En C++ `std::getline` producía 4 campos, pero en Java `split(";", -1)` produce **5 elementos**: `[..., " ", ""]` y descartaría a Emilia si exigimos `length == 4`. | Usar `linea.split(";", -1)`. Si `campos.length == 5 && campos[4].isBlank()`, normalizar tomando `campos[0..3]`. Si `campos.length == 5 && !campos[4].isBlank()`, rechazar como línea malformada. |
| **2** | Campos vacíos finales sin espacio (`...; influenza, 02/10/2026;`) | `split(";")` sin límite negativo descarta strings vacíos finales y devuelve longitud 3. | Siempre usar `split(";", -1)` para conservar campos vacíos finales. |
| **3** | **Líneas 1–5:** `Gael, Razo, Montanez; ...`, `Maria de Jesus, De la Torre, Cazares; ...` | Comas internas en el nombre del paciente. | El campo 0 (`nombre`) **jamás** se divide por `,`; solo los campos 2 y 3 (vacunas) usan `,` como separador de pares `vacuna, fecha`. |
| **4** | **Líneas 2, 3, 6, 12:** Listas vacías representadas como espacio en blanco (`; ;`) o punto (`; .`) | Error de parseo al intentar dividir `.` en parejas. | `parseVacunas`: tras `trim()`, si `texto.isEmpty() || texto.equals(".")` retornar `List.of()`. Validar paridad (`tokens.length % 2 == 0`) y nombres no vacíos. |
| **5** | **Líneas 4–5 vs 1, 7, 9:** `hepatitis b` vs `hepatitis B` y posible BOM UTF-8 | Búsquedas sensibles a mayúsculas fallan; BOM rompe el primer nombre. | Limpiar `\uFEFF` en la línea 1; ordenamiento y búsquedas siempre case-insensitive (`Locale.ROOT`). |

### 3.4 Serialización y Persistencia Canónica (`PacienteFileSerializer`)

Al persistir cambios (alta de paciente o nueva vacuna):
- Validar que el nombre del paciente no contenga `;` ni saltos de línea, y que el nombre de vacuna no contenga `;`, `,` ni saltos de línea.
- Formato canónico por línea:
  `nombre; dd/MM/uuuu; <aplicadas o vacío>; <proximas o ".">`
- Escritura atómica dentro del `WriteLock`: escribir en `pacientes.txt.tmp` (UTF-8) -> `FileChannel.force(true)` -> `Files.move(tmp, target, REPLACE_EXISTING, ATOMIC_MOVE)` (con respaldo a `REPLACE_EXISTING` si el FS no soporta `ATOMIC_MOVE`).

---

## 4. Arquitectura de Red, Protocolo TCP y Concurrencia

### 4.1 Diagrama de Arquitectura y Concurrencia (Mermaid)

```mermaid
flowchart LR
    subgraph Clientes["Clientes Distribuidos (Local / LAN / Docker)"]
        GUI["Cliente GUI\nSwing + FlatLaf\nCatppuccin Mocha/Latte"]
        TUI1["Cliente TUI #1\nLanterna TrueColor\n(Maq2 / Terminal)"]
        TUI2["Cliente TUI #2\nLanterna TrueColor\n(Maq3 / Docker)"]
    end

    subgraph Core["Capa client-core"]
        TCPC["VacunasTcpClient\nSocket TCP + NDJSON\nSecuencia FIFO"]
    end

    GUI --> TCPC
    TUI1 --> TCPC
    TUI2 --> TCPC

    subgraph Server["Servidor Centralizado (VacunasServer :5050)"]
        SS["ServerSocket :5050\n+ Semaphore(maxClients, fair)"]

        subgraph Handlers["Hilo Dedicado por Cliente"]
            CH1["client-handler-1\n(Thread dedicado + socketWriteLock)"]
            CH2["client-handler-2\n(Thread dedicado + socketWriteLock)"]
            CHN["client-handler-N\n(Thread dedicado + socketWriteLock)"]
        end

        subgraph Pool["Pool Interno Multihilo (ExecutorService >= 4 hilos)"]
            W1["worker-pool-1\nChunk 1 / Rama A"]
            W2["worker-pool-2\nChunk 2 / Rama B"]
            W3["worker-pool-3\nChunk 3"]
            W4["worker-pool-4\nChunk 4"]
        end

        LOCK["ReentrantReadWriteLock(fair=true)\nReadLock (compartido) / WriteLock (exclusivo)"]
        MEM["Memoria: List de Pacientes inmutables"]
        DISK[("Archivo único:\nserver/data/pacientes.txt\n(tmp + fsync + atomic move)")]
    end

    TCPC ==>|"TCP NDJSON\nRequestEnvelope (reqId, seq)"| SS
    SS --> CH1
    SS --> CH2
    SS --> CHN

    CH1 -->|"Particiona K >= 2 tareas hoja"| W1
    CH1 -->|"Particiona K >= 2 tareas hoja"| W2
    CH2 -->|"COBEGIN-COEND"| W3
    CH2 -->|"COBEGIN-COEND"| W4

    CH1 -.->|"Adquiere ReadLock / WriteLock"| LOCK
    CH2 -.->|"Adquiere ReadLock / WriteLock"| LOCK
    CHN -.->|"Adquiere ReadLock / WriteLock"| LOCK

    LOCK --> MEM
    LOCK -->|"Solo bajo WriteLock"| DISK

    CH1 -.->|"ResponseEnvelope ordenado + meta(hilos)"| TCPC
```

### 4.2 Flujo Secuencial de una Operación (`COBEGIN-COEND` y Escritura)

```mermaid
sequenceDiagram
    autonumber
    participant C as Cliente (TUI/GUI)
    participant CH as client-handler-k
    participant RW as ReentrantReadWriteLock(fair)
    participant W1 as worker-pool-1
    participant W2 as worker-pool-2
    participant FS as pacientes.txt

    rect rgb(49, 50, 68)
        Note over C,W2: Caso A — Lectura Paralela (Op 8, Op 14 o COBEGIN-COEND)
        C->>CH: RequestEnvelope (reqId r-1, seq 1, OP_COMBINED_COBEGIN_COEND)
        CH->>RW: readLock().lock()
        par COBEGIN (Mínimo 2 hilos internos simultáneos)
            CH->>W1: Rama A - Op 8 (ordenar alfabéticamente y paginar 5 en 5)
            CH->>W2: Rama B - Op 14 (filtrar mes/año, edad exacta y ordenar)
        end
        W1-->>CH: Resultado Op 8 + threadId/name
        W2-->>CH: Resultado Op 14 + threadId/name
        Note over CH: COEND — Consolida resultados determinísticamente
        CH->>RW: readLock().unlock()
        CH-->>C: ResponseEnvelope (reqId r-1, seq 1, workers W1 y W2, lock READ)
    end

    rect rgb(69, 71, 90)
        Note over C,FS: Caso B — Escritura Sincronizada (Alta Paciente / Nueva Vacuna)
        C->>CH: RequestEnvelope (reqId r-2, seq 2, OP_ADD_VACCINE)
        CH->>RW: writeLock().lock()
        par Búsqueda y validación paralela (2 workers)
            CH->>W1: Buscar paciente en mitad 1
            CH->>W2: Buscar paciente en mitad 2
        end
        W1-->>CH: Índice encontrado / -1
        W2-->>CH: Índice encontrado / -1
        CH->>CH: Crea nuevo record Paciente inmutable y actualiza lista
        CH->>FS: Escribe pacientes.txt.tmp -> fsync -> ATOMIC_MOVE
        CH->>RW: writeLock().unlock()
        CH-->>C: ResponseEnvelope (reqId r-2, seq 2, workers W1 y W2, lock WRITE)
    end
```

### 4.3 Catálogo de Operaciones y Paralelismo Interno Garantizado

| Código (`OperationType`) | Descripción | Lock | Estrategia Paralela Interna (≥ 2 Hilos Garantizados) |
|---|---|---|---|
| `OP8_LIST_PAGINATED` | **Base (Op. 8):** Lista alfabética case-insensitive de todos los pacientes y vacunas, paginados de **5 en 5** (`page`, `pageSize=5`). | `READ` | Divide la lista en `K >= 2` chunks -> cada worker ordena su chunk alfabéticamente -> `ClientHandler` aplica **k-way merge** determinístico y recorta la página solicitada. |
| `OP14_APPLIED_BY_MONTH` | **Base (Op. 14):** Dada `workDate` (`DD/MM/AAAA`), filtra pacientes con vacunas *aplicadas* en ese mes/año, ordena alfabéticamente y retorna nombre, edad exacta, vacuna y fecha. | `READ` | Divide en `K >= 2` chunks -> cada worker filtra vacunas del `(mes, año)`, calcula edad exacta y ordena su chunk -> `ClientHandler` aplica k-way merge. |
| `OP_COMBINED_COBEGIN_COEND` | **Paralelismo de tareas (Práctica 4):** Ejecuta simultáneamente Op. 8 y Op. 14 sobre el mismo snapshot consistente. | `READ` | `COBEGIN`: lanza Rama A (Op. 8) y Rama B (Op. 14) en paralelo en `workerPool` -> `COEND` (`CompletableFuture.allOf`). |
| `OP_UPCOMING_BY_MONTH` | **Complementaria lectura:** Filtra y ordena pacientes con vacunas *próximas* en un `(mes, año)`. | `READ` | Particionamiento en `K >= 2` chunks -> filtro + edad + orden parcial -> k-way merge. |
| `OP_SEARCH` | **Complementaria lectura:** Búsqueda case-insensitive por subcadena en nombre de paciente o nombre de vacuna (aplicada o próxima). | `READ` | Particionamiento en `K >= 2` chunks -> coincidencia en paralelo -> k-way merge alfabético. |
| `OP_ADD_PATIENT` | **Complementaria escritura:** Alta de nuevo paciente con persistencia en `pacientes.txt`. | `WRITE` | Validación y detección de duplicado particionada en `K >= 2` workers bajo `WriteLock` -> inserción inmutable -> persistencia atómica en disco. |
| `OP_ADD_VACCINE` | **Complementaria escritura:** Registra nueva vacuna (`APLICADA` o `PROXIMA`) a un paciente existente (con opción de retirar coincidencia de `proximas`) y persiste. | `WRITE` | Localización paralela del paciente y verificación de duplicado en `K >= 2` workers bajo `WriteLock` -> reemplazo de `record` -> persistencia atómica. |
| `OP_PING_STATUS` | **Diagnóstico / Heartbeat:** Salud del servidor, total de pacientes, clientes activos, tamaño del pool y métricas. | `READ` | Lectura rápida de estado + métricas lock-free para actualizar el indicador en GUI/TUI. |

> [!IMPORTANT]
> **Regla anti-degeneración del paralelismo:** Si `pacientes.size() >= 2`, el motor siempre usa `partitions = Math.min(configuredPartitions, pacientes.size())` con mínimo `2`. Así, con los 15 pacientes base, cada lectura/escritura divide el trabajo en chunks reales (p. ej. 2 o 4 chunks) ejecutados por hilos distintos del `workerPool` y reportados en `ExecutionMetadata.workerThreads`.

### 4.4 Protocolo NDJSON (Especificación de Mensajes)

Cada mensaje es **una sola línea JSON UTF-8** terminada en `\n` (límite defensivo: 1 MB por línea).

**Ejemplo de petición (`RequestEnvelope`):**
```json
{
  "requestId": "c2-0004",
  "sequence": 4,
  "operation": "OP14_APPLIED_BY_MONTH",
  "clientLabel": "Maq2-GUI",
  "payload": {
    "workDate": "15/10/2026"
  }
}
```

**Ejemplo de respuesta (`ResponseEnvelope`):**
```json
{
  "requestId": "c2-0004",
  "sequence": 4,
  "operation": "OP14_APPLIED_BY_MONTH",
  "status": "OK",
  "errorCode": null,
  "errorMessage": null,
  "meta": {
    "clientHandlerThread": "client-handler-2 (id=41)",
    "workerThreads": ["worker-pool-1 (id=29)", "worker-pool-3 (id=31)"],
    "lockMode": "READ",
    "partitions": 2,
    "durationMs": 3,
    "serverTimestamp": "2026-11-21T14:10:05.120-06:00"
  },
  "data": {
    "workDate": "15/10/2026",
    "month": 10,
    "year": 2026,
    "totalMatched": 4,
    "items": [
      {
        "nombre": "Camila Fernandez Ruiz",
        "edad": 4,
        "vacunas": [
          { "nombre": "sarampion", "fecha": "07/10/2026" },
          { "nombre": "influenza", "fecha": "08/10/2026" }
        ]
      }
    ]
  }
}
```

---

## 5. Estrategia de Sincronización y Prevención de Deadlocks

### 5.1 Mapa de Recursos Compartidos y Mecanismos

| Recurso Compartido | Mecanismo de Sincronización | Propósito y Garantía |
|---|---|---|
| **Capacidad de clientes simultáneos** | `Semaphore(maxClients, true)` | Control de admisión justo; libera el permiso siempre en `finally` al cerrar el `Socket`. |
| **Colección en memoria + `pacientes.txt`** | `ReentrantReadWriteLock(true)` (único lock unificado) | Permite N lectores concurrentes (`ReadLock`) y 1 escritor exclusivo (`WriteLock`). Al unificar memoria + disco bajo el mismo candado, jamás existe divergencia entre RAM y archivo ni lecturas de archivos a medio escribir. |
| **Stream de salida TCP de cada cliente** | Monitor `synchronized (socketWriteLock)` por instancia de `ClientHandler` | Garantiza escritura atómica de cada línea NDJSON en el `Socket` sin entrelazar bytes ni mezclar respuestas entre clientes. |
| **Contadores y estadísticas globales** | `AtomicLong` / `AtomicInteger` (`ServerMetrics`) | Telemetría en tiempo real 100% libre de bloqueos. |
| **Entidades `Paciente` y `Vacuna`** | `record` inmutables + `List.copyOf` | Seguridad de hilos por diseño; los workers jamás mutan objetos compartidos. |

### 5.2 Reglas Estrictas Anti-Deadlock y Anti-Race Condition

1. **Orden estricto y acíclico de adquisición:** `connectionSemaphore` (vida de la conexión) -> `dataLock` (duración del cálculo, liberado en `finally` **antes** de escribir por red) -> `socketWriteLock` (solo serialización TCP). Nunca se solicita `dataLock` manteniendo `socketWriteLock`.
2. **Prohibición absoluta de Lock Upgrading:** Ningún hilo intenta adquirir `writeLock()` mientras sostiene `readLock()` (lo cual produciría deadlock inmediato en `ReentrantReadWriteLock`).
3. **Tareas hoja en el `workerPool` (cero Thread-Pool Starvation):** Solo `client-handler-*` (fuera del `workerPool`) invoca `invokeAll`/`CompletableFuture.allOf(...).join()`. Ninguna tarea dentro de `workerPool` puede enviar subtareas bloqueantes al mismo `workerPool`.
4. **Prevención de inanición de escritores:** `new ReentrantReadWriteLock(true)` activa la cola FIFO justa para que una ráfaga de clientes leyendo (Op. 8 / Op. 14) no bloquee indefinidamente una operación de alta (`WriteLock`).
5. **Retorno ordenado garantizado por cliente:** Cada `ClientHandler` procesa el flujo del cliente en orden estricto FIFO y refleja `(requestId, sequence)`. En el cliente (`VacunasTcpClient`), un candado de canal serializa envío-recepción y valida `response.requestId` y `response.sequence`.

---

## 6. Diseño de la Capa Visual Moderna (Catppuccin Mocha & Latte)

### 6.1 Paleta Oficial Catppuccin (Tokens Compartidos en `CatppuccinPalette.java`)

| Token Semántico | Catppuccin Mocha (Dark) | Catppuccin Latte (Light) | Uso en GUI y TUI |
|---|---|---|---|
| **Crust** | `#11111b` | `#dce0e8` | Barra de telemetría inferior / bordes profundos |
| **Mantle** | `#181825` | `#e6e9ef` | Barra lateral, barra superior y encabezados de tabla |
| **Base** | `#1e1e2e` | `#eff1f5` | Lienzo principal de trabajo y fondo de tablas |
| **Surface 0** | `#313244` | `#ccd0da` | Tarjetas elevadas, inputs, botones secundarios, filas alternas |
| **Surface 1** | `#45475a` | `#bcc0cc` | Hover, bordes sutiles y divisores |
| **Surface 2** | `#585b70` | `#acb0be` | Bordes activos, thumbs de scrollbar |
| **Overlay 0** | `#6c7086` | `#9ca0b0` | Placeholders y elementos deshabilitados |
| **Subtext 0** | `#a6adc8` | `#6c6f85` | Etiquetas secundarias y metadatos |
| **Text** | `#cdd6f4` | `#4c4f69` | Texto principal |
| **Mauve (Acento Primario)** | `#cba6f7` | `#8839ef` | Botón activo sidebar, CTA principal, anillo de foco |
| **Blue (Info / Read)** | `#89b4fa` | `#1e66f5` | Badge de hilos workers, indicador `READ Lock` |
| **Green (Éxito)** | `#a6e3a1` | `#40a02b` | Estado "Conectado", chip vacuna aplicada |
| **Peach (Escritura / Alerta)** | `#fab387` | `#fe640b` | Indicador `WRITE Lock`, chip vacuna próxima |
| **Yellow (Paralelo)** | `#f9e2af` | `#df8e1d` | Badge `COBEGIN-COEND`, latencia |
| **Red (Error)** | `#f38ba8` | `#d20f39` | Desconectado, errores de validación |
| **Teal (KPI)** | `#94e2d5` | `#179299` | Contadores de edad y resumen |

### 6.2 Arquitectura GUI (`client-gui`: Swing + FlatLaf 3.8 + `flatlaf-extras`)

- **Temas FlatLaf propios:** `CatppuccinMochaLaf extends FlatDarkLaf` y `CatppuccinLatteLaf extends FlatLightLaf`, acompañados de `FlatLaf.properties` (común) + `CatppuccinMochaLaf.properties` + `CatppuccinLatteLaf.properties`:
  - Esquinas redondeadas (`Component.arc=12`, `Button.arc=12`, `TextComponent.arc=10`, `ScrollBar.thumbArc=999`, `ScrollBar.width=10`).
  - Tablas modernas (`Table.rowHeight=36`, `Table.intercellSpacing=0,1`, selección tintada con `Mauve`/`Surface1`, padding horizontal).
  - Tipografía nítida con antialiasing (`-Dawt.useSystemAAFontSettings=on -Dswing.aatext=true`), prefiriendo `Inter` / `Noto Sans` (UI) y `JetBrains Mono` (fechas, badges de hilos y telemetría) con fallback seguro.
- **Cambio dinámico de tema en vivo (`ThemeManager`):**
  1. `FlatAnimatedLafChange.showSnapshot()`
  2. `CatppuccinMochaLaf.setup()` o `CatppuccinLatteLaf.setup()`
  3. `FlatLaf.updateUI()` + notificación a listeners registrados para repintar tarjetas/badges con tokens Catppuccin
  4. `FlatAnimatedLafChange.hideSnapshotWithAnimation()`
- **Layout tipo Dashboard:**
  - **Header (`Mantle`):** Logo/título, píldora interactiva de conexión (`host:port` + botón Conectar/Desconectar), selector global de fecha de trabajo (`DD/MM/AAAA`), y toggle de tema `Mocha / Latte`.
  - **Sidebar (`Mantle`, 230px):** Navegación con indicador lateral `Mauve`:
    1. `Op. 8 · Pacientes (5 en 5)`
    2. `Op. 14 · Aplicadas del Mes`
    3. `Paralelo · COBEGIN-COEND`
    4. `Próximas y Búsqueda`
    5. `Alta / Nueva Vacuna`
  - **Área Central (`CardLayout` sobre `Base` + tarjetas `Surface0`):**
    - *Op. 8:* Tabla estilizada + panel lateral de detalle con chips verdes (aplicadas) y durazno (próximas) + paginador (`Anterior` · `Página X de Y (1–5 de 15)` · `Siguiente`).
    - *Op. 14:* Barra de fecha `DD/MM/AAAA` + tarjetas KPI (pacientes y dosis del mes) + tabla (`Nombre`, `Edad`, `Vacuna`, `Fecha`).
    - *COBEGIN-COEND:* `JSplitPane` simultáneo mostrando resultados de Op. 8 y Op. 14 con badges de las ramas paralelas ejecutadas.
    - *Búsqueda / Próximas:* Filtro rápido por mes/año (próximas) o búsqueda textual por paciente/vacuna.
    - *Escritura (`WriteLock`):* Formularios modernos para alta de paciente y registro de vacuna con validación instantánea de `DD/MM/AAAA`.
  - **Barra Inferior de Telemetría (`Crust`):** Muestra en cada respuesta: estado TCP, `clientHandlerThread`, lista de `workerThreads`, `lockMode` (`READ`/`WRITE`), `sequence` y `durationMs`.
- **No bloqueo del EDT:** Toda llamada de red corre mediante `SwingWorker`, mostrando estado de carga sin congelar la interfaz.
- **Compatibilidad Hyprland / Wayland:** El lanzador `scripts/run-client.sh` exporta automáticamente `_JAVA_AWT_WM_NONREPARENTING=1` cuando detecta `XDG_SESSION_TYPE=wayland` o `HYPRLAND_INSTANCE_SIGNATURE`, evitando ventanas Swing en blanco bajo gestores de ventanas tiling.

### 6.3 Arquitectura TUI (`client-tui`: Lanterna 3.1.5 True-Color)

- **Terminal nativo obligatorio en Arch/Hyprland/Docker:** Inicializar con `new DefaultTerminalFactory().setForceTextTerminal(true).createTerminal()` para renderizar dentro del emulador de terminal real (Kitty, Alacritty, Foot, WezTerm, SSH, Docker TTY) y evitar que Lanterna abra un `SwingTerminalFrame`.
- **Paleta 24-bit RGB:** `CatppuccinLanternaTheme` construye instancias de `SimpleTheme` / `PropertyTheme` con `TextColor.RGB(r, g, b)` exactos para Mocha y Latte.
- **Toggle dinámico de tema:** Atajo `F2` (o botón `[T] Tema`) cambia inmediatamente entre Mocha y Latte llamando a `textGUI.setTheme(...)` e invalidando la pantalla activa.
- **Navegación fluida por teclado:** Menú principal con teclas rápidas (`1`–`6`), tablas navegables con flechas, paginación `P`/`N` en Op. 8, `Enter` para ver detalle completo de vacunas y barra de telemetría inferior fija con los hilos del servidor.

---

## 7. Estrategia de Pruebas, Red Local (LAN) y Docker

### 7.1 Pruebas Automatizadas (`mvn test`)

| Suite | Módulo | Qué verifica |
|---|---|---|
| `FechaParserTest` | `common` | Bisiestos (`29/02/2024` ok, `29/02/2023` y `29/02/1900` fail), meses de 30/31 días, formato estricto. |
| `PacienteFileParserTest` | `common` | Carga íntegra de las **15 líneas reales** de `pacientes.txt` (incluyendo línea 10 `Emilia Vargas Soto; ...; ;`, línea 6 `; ; .`, nombres con comas) y fidelidad round-trip al serializar. |
| `ProtocolCodecTest` | `common` | Serialización/deserialización NDJSON en 1 sola línea (sin `\n` internos) de todos los sobres y DTOs. |
| `ParallelOperationEngineTest` | `server` | Exactitud de Op. 8 (orden alfabético y 3 páginas de 5), Op. 14 para `15/10/2026` (exactamente 4 pacientes: Camila, Emilia, Gael, Isabela con edades exactas), `COBEGIN-COEND` equivalente a Op. 8 + Op. 14, y aserción de `workerThreads.size() >= 2`. |
| `ConcurrencyIntegrationTest` | `server` | Levanta `VacunasServer` real en puerto efímero; lanza **12 clientes TCP concurrentes** (lectores + escritores simultáneos con `CountDownLatch`). Verifica: 0 errores, 0 deadlocks, `requestId`/`sequence` estrictamente en orden por cliente, `clientHandlerThread` distinto por cliente, `>= 2` workers por petición e integridad final en disco de `pacientes.txt`. |

### 7.2 Despliegue y Pruebas en Red Local (Arch Linux — Maq1, Maq2, Maq3)

1. **Arrancar servidor en Maq1 (escuchando en todas las interfaces):**
   ```bash
   ./scripts/run-server.sh --bind 0.0.0.0 --port 5050 --data-file server/data/pacientes.txt --workers 4
   ```
2. **Verificar IP LAN y puerto abierto en Arch Linux:**
   ```bash
   ip -4 addr show scope global          # Obtener IP LAN de Maq1 (ej. 192.168.1.50)
   ss -tulpn | grep 5050                 # Confirmar java escuchando en *:5050
   ```
3. **Firewall en Arch Linux (solo durante pruebas; restaurar al concluir):**
   - **Con `ufw`:**
     ```bash
     sudo ufw status
     sudo ufw allow 5050/tcp             # Recomendado: abrir solo el puerto del proyecto
     # (Si se requiere prueba sin firewall según rúbrica: sudo ufw disable ... y al terminar: sudo ufw enable)
     ```
   - **Con `firewalld`:**
     ```bash
     sudo firewall-cmd --add-port=5050/tcp   # Regla temporal (se revierte al recargar)
     ```
   - **Con `iptables` / `nftables`:**
     ```bash
     sudo iptables -L INPUT -n -v
     sudo iptables -I INPUT -p tcp --dport 5050 -j ACCEPT
     # Al finalizar pruebas:
     sudo iptables -D INPUT -p tcp --dport 5050 -j ACCEPT
     ```
4. **Higiene de sockets/build (requisito de rúbrica):**
   - Limpiar compilaciones previas con `mvn clean`, verificar que no haya procesos Java huérfanos reteniendo el puerto (`ss -tulpn | grep 5050`) ni archivos temporales residuales (`server/data/pacientes.txt.tmp`).
5. **Conectar clientes desde Maq2, Maq3 o múltiples terminales en Maq1:**
   ```bash
   nc -zv 192.168.1.50 5050
   ./scripts/run-client.sh --gui --host 192.168.1.50 --port 5050 --theme mocha --name Maq1-GUI
   ./scripts/run-client.sh --tui --host 192.168.1.50 --port 5050 --theme latte --name Maq2-TUI
   ```

### 7.3 Simulación Multi-Máquina con Docker Compose (Opcional)

`docker-compose.yml` definirá una red bridge `vacunas-net` (`172.28.0.0/24`):
- `server` (`172.28.0.10`): expone `5050:5050` al host y monta `./server/data:/app/data`.
- `client-maq2` (`172.28.0.20`) y `client-maq3` (`172.28.0.30`): contenedores interactivos con `client-tui.jar` conectados a `server:5050` (`docker compose run --rm client-maq2`).
- El cliente GUI nativo en Arch Linux también puede conectarse simultáneamente a `127.0.0.1:5050` mientras los contenedores TUI operan en paralelo.

---

## 8. Roadmap de Implementación por Fases (Tareas Atómicas para Subagentes)

| Fase | Subagente / Módulo | Tareas Atómicas | Criterio de Verificación |
|---|---|---|---|
| **Fase 1** | *Scaffold & `common`* | 1. Crear parent `pom.xml` y POMs de los 5 módulos (`release 27`).<br>2. Copiar `../Práctica de base/pacientes.txt` a `server/data/pacientes.txt`.<br>3. Implementar `Vacuna`, `Paciente`, `FechaParser`, `PacienteFileParser`, `PacienteFileSerializer`, protocolo NDJSON (`ProtocolCodec`, `RequestEnvelope`, `ResponseEnvelope`, DTOs) y `CatppuccinPalette`.<br>4. Escribir tests unitarios de `common`. | `mvn -pl common test` verde (15/15 líneas reales parseadas, bisiestos validados, round-trip NDJSON). |
| **Fase 2** | *`server` (Concurrencia & Sockets)* | 1. Implementar `PacienteRepository` (`ReentrantReadWriteLock(true)` + persistencia atómica `tmp`+`fsync`+`ATOMIC_MOVE`).<br>2. Implementar `ParallelOperationEngine` (pool interno >= 4 hilos, particionamiento `K >= 2`, k-way merge y `COBEGIN-COEND`).<br>3. Implementar `OperationDispatcher`, `ServerMetrics`, `ClientHandler` (hilo dedicado + `socketWriteLock`) y `VacunasServer` (`ServerSocket` + `Semaphore`).<br>4. Escribir `ParallelOperationEngineTest` y `ConcurrencyIntegrationTest` (12 clientes simultáneos). | `mvn -pl server -am test` verde; cero condiciones de carrera, `>= 2` workers verificados y persistencia íntegra. |
| **Fase 3** | *`client-core`* | 1. Implementar `ClientConfig` (CLI `--tui`/`--gui`, `--host`, `--port`, `--theme`, `--name`).<br>2. Implementar `VacunasTcpClient` (socket persistente, secuencia FIFO, verificación estricta de `requestId`/`sequence`) y `VacunasClientService`.<br>3. Tests unitarios de configuración y protocolo de cliente. | `mvn -pl client-core -am test` verde. |
| **Fase 4A** *(paralelizable)* | *`client-tui` (Lanterna)* | 1. Implementar `CatppuccinLanternaTheme` (Mocha/Latte 24-bit RGB).<br>2. Implementar `MainTuiApp` (`setForceTextTerminal(true)`), vistas de Op. 8 (paginación 5 en 5), Op. 14, `COBEGIN-COEND`, búsqueda/próximas, alta/vacuna, barra de telemetría de hilos y toggle de tema `F2`. | `mvn -pl client-tui -am package` genera fat-JAR funcional y conecta al servidor en terminal real. |
| **Fase 4B** *(paralelizable)* | *`client-gui` (Swing + FlatLaf)* | 1. Crear `CatppuccinMochaLaf`, `CatppuccinLatteLaf`, archivos `.properties` y `ThemeManager` con `FlatAnimatedLafChange`.<br>2. Construir `DashboardFrame`, componentes estilizados (tarjetas, chips, barra de telemetría) y los 5 paneles de operación usando `SwingWorker`. | `mvn -pl client-gui -am package` genera fat-JAR funcional; arranque limpio en Wayland/Hyprland con toggle animado Mocha/Latte. |
| **Fase 5** | *Integración, Scripts & Docker* | 1. Crear `scripts/run-server.sh`, `scripts/run-client.sh` (con soporte `--tui`/`--gui` y `_JAVA_AWT_WM_NONREPARENTING=1`).<br>2. Crear `docker/Dockerfile.server`, `docker/Dockerfile.client-tui` y `docker-compose.yml`.<br>3. Ejecutar build completo `mvn clean verify` y prueba integral multi-cliente (GUI + múltiples TUI + Docker opcional). | `mvn clean verify` exitoso sin warnings críticos; demostración real de concurrencia multi-cliente y cambio de temas en vivo. |

---

## 9. Preguntas Breves de Confirmación Antes de Implementar

1. **Ubicación del proyecto y datos semilla:** ¿Creamos la estructura Maven directamente en la raíz de `Proyecto Final/` copiando `../Práctica de base/pacientes.txt` hacia `server/data/pacientes.txt` como archivo inicial del servidor?
2. **Selector `--tui` / `--gui`:** ¿Prefieres mantener los **5 módulos exactos** (`common`, `server`, `client-core`, `client-tui`, `client-gui`) junto con un script unificado `./scripts/run-client.sh --tui|--gui --host ... --port ...` (lo que mantiene `client-tui.jar` ultraligero sin Swing para Docker/SSH), o prefieres añadir además un 6.º módulo empaquetador `client-launcher` que genere un solo `.jar` con `--tui`/`--gui`?
