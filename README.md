# Sistema Cliente-Servidor Multihilo de Gestión de Vacunas Pediátricas

- **Institución:** Benemérita Universidad Autónoma de Puebla (BUAP) — Facultad de Ciencias de la Computación
- **Materia:** Programación Concurrente y Paralela (Otoño 2026)
- **Profesora:** Dra. Hilda Castillo Zacatelco
- **Integrantes:**
  - García Vera Oscar Uriel
  - López Momox Limhi Gerson
  - Mestizo Piedra Jimmy Joey
  - Razo Montañez Gael Askary

---

## Descripción General

Sistema distribuido **Cliente-Servidor** desarrollado en Java sobre **Sockets TCP**, diseñado para administrar los expedientes y esquemas de vacunación de pacientes pediátricos almacenados de forma centralizada en [`server/data/pacientes.txt`](server/data/pacientes.txt).

Cada conexión entrante es atendida por un hilo dedicado en el servidor central y cada operación clínica se particiona internamente en **al menos 2 hilos trabajadores simultáneos** antes de consolidar los resultados y devolver la respuesta ordenada únicamente al cliente solicitante.

---

## Arquitectura y Concurrencia

```mermaid
flowchart LR
    subgraph Clientes["Clientes Distribuidos (Linux / Windows / Docker)"]
        GUI["Cliente GUI\nSwing + FlatLaf\nCatppuccin Mocha / Latte"]
        TUI["Cliente TUI\nLanterna True-Color\nCatppuccin Mocha / Latte"]
    end

    subgraph Core["client-core"]
        TCP["VacunasTcpClient\nTCP + NDJSON (UTF-8)\nValidación sequence / requestId"]
    end

    GUI --> TCP
    TUI --> TCP

    subgraph Servidor["Servidor Centralizado (VacunasServer :5050)"]
        SS["ServerSocket :5050\n+ Semaphore(maxClients, fair)"]
        CH["Hilo dedicado por cliente\nclient-handler-1..N\n+ monitor socketWriteLock"]
        POOL["Pool interno multihilo\nworker-pool-1..N\n(>= 2 trabajadores por operación)"]
        RW["ReentrantReadWriteLock(fair=true)\nLecturas concurrentes / Escritura exclusiva"]
        MEM["Colección inmutable en memoria"]
        FILE[("server/data/pacientes.txt\nPersistencia atómica\n(.tmp + fsync + ATOMIC_MOVE)")]
    end

    TCP ==>|"NDJSON por línea"| SS
    SS --> CH
    CH --> POOL
    CH -.-> RW
    RW --> MEM
    RW -->|"Solo bajo WriteLock"| FILE
    CH -.->|"Respuesta ordenada + telemetría de hilos"| TCP
```

### Características Técnicas Clave
- **Hilo exclusivo por cliente:** Cada `Socket` aceptado recibe su propio hilo de plataforma (`client-handler-<id>`), limitado por un `Semaphore(maxClients, true)` justo y protegido contra conexiones inactivas (`SO_TIMEOUT` y `SO_KEEPALIVE`).
- **Procesamiento interno paralelo (≥ 2 hilos por operación):** `ParallelOperationEngine` divide los datos en `K >= 2` particiones despachadas en carriles independientes (`worker-pool-1..N`) con tareas hoja (sin dependencias entre trabajadores para evitar deadlocks) y consolidación determinística mediante *k-way merge*.
- **Sincronización estricta y persistencia segura:** Un único `ReentrantReadWriteLock(true)` protege la colección en memoria (`ArrayList` inmutable + índice hash normalizado $O(1)$ en `PacienteRepository`) y la escritura atómica en disco (`.tmp` + `FileChannel.force(true)` + `ATOMIC_MOVE`). Las modificaciones conservan la posición original del registro en `pacientes.txt` y las altas nuevas se agregan al final.
- **Formato natural de nombres y autocompletado:** `NombreFormato` mantiene las comas canónicas en almacenamiento (`Gael, Razo, Montanez`), mientras GUI (`SuggestionCatalog` + `AutoSuggestSupport`) y TUI (`TuiSupport.pickWithSuggestions`) muestran nombres limpios sin comas (`Gael Razo Montanez`), capturan en 3 campos separados y sugieren pacientes/vacunas ignorando comas, acentos y orden de palabras.
- **Agenda clínica flexible:** La consulta de vacunas próximas (`AgendaDateMode`) permite filtrar de forma independiente o combinada por fecha (`Próximos 7 días`, `Fecha exacta` o `Cualquier fecha`), paciente y/o vacuna.
- **Retorno ordenado y trazabilidad:** Protocolo NDJSON sobre TCP con `requestId`, `sequence` FIFO y metadatos de ejecución (`clientHandlerThread`, `workerThreads`, `lockMode`, latencia en ms).
- **Doble interfaz moderna con Catppuccin:**
  - **GUI (`client-gui`):** Swing + FlatLaf 3.8 con bordes redondeados, iconografía vectorial en `Graphics2D`, tabla paginada, chips diferenciados y barra inferior de telemetría.
  - **TUI (`client-tui`):** Lanterna 3.1.5 en modo texto para ejecutar múltiples terminales concurrentes o sesiones remotas/Docker.
  - **Temas fijos:** Alternancia en tiempo real entre **Catppuccin Mocha (Oscuro)** y **Catppuccin Latte (Claro)** usando **Sapphire** como acento principal y **Peach** como acento secundario.

---

## Estructura del Proyecto (Maven Multi-Módulo)

| Módulo | Responsabilidad |
|---|---|
| `common` | Entidades inmutables (`Paciente`, `Vacuna`), validación estricta de fechas (`dd/MM/uuuu` con años bisiestos), formato almacén-interfaz (`NombreFormato`), parser/serializador de `pacientes.txt`, protocolo NDJSON (`AgendaDateMode`) y paleta Catppuccin. |
| `server` | Servidor TCP centralizado (`VacunasServer`, `ClientHandler`), repositorio sincronizado con índice hash $O(1)$ (`PacienteRepository`), motor paralelo (`ParallelOperationEngine`) y métricas (`ServerMetrics`). |
| `client-core` | Capa de red desacoplada (`VacunasTcpClient`, `VacunasClientService`, `ClientConfig`) reutilizada por GUI y TUI. |
| `client-gui` | Interfaz gráfica de escritorio (Swing + FlatLaf + sugerencias en vivo + transición animada Mocha/Latte). |
| `client-tui` | Interfaz de terminal ligera (Lanterna True-Color + selector interactivo de sugerencias + cambio dinámico con `F2`). |

### Las 14 Funcionalidades Clínicas (Organizadas en 5 Secciones)

1. **Directorio de Pacientes**
   - Listado alfabético de solo nombres.
   - Listado alfabético con toda la información del paciente, paginado de 5 en 5.
   - Consulta detallada de un paciente específico (con sugerencias en vivo).
2. **Gestión de Pacientes** *(WriteLock)*
   - Registrar nuevo paciente en 3 campos separados (*Nombre(s)*, *Primer Apellido*, *Segundo Apellido*), agregado al final de `pacientes.txt`.
   - Modificar nombre o fecha de nacimiento buscando por nombre o por fecha de nacimiento.
   - Eliminar información de un paciente.
3. **Gestión de Vacunas** *(WriteLock)*
   - Registrar aplicación de vacuna a un paciente.
   - Agregar nombre y fecha de vacuna próxima a realizarse.
   - Modificar o eliminar una vacuna buscando por nombre de paciente.
4. **Consultas y Agenda**
   - Buscar pacientes por intervalo de edades según la fecha de trabajo.
   - Agenda flexible de vacunas próximas por fecha (`Próximos 7 días`, `Fecha exacta`, `Cualquier fecha`), paciente y/o vacuna.
   - Pacientes (en orden alfabético) que recibieron vacunas en el mes actual (nombre, edad, vacunas y fecha).
5. **Estadísticas**
   - Total de vacunas aplicadas en la última semana respecto a la fecha de trabajo.
   - Total de una determinada vacuna próxima a aplicarse en el siguiente mes.

---

## Requisitos Previos

- **Java Development Kit (JDK):** **25 (LTS, recomendado) o superior** (compilado con `maven.compiler.release = 21`; probado en OpenJDK 25–27). **Nota importante:** se recomienda evitar JDK 21, ya que dependencias recientes usadas en las pruebas y empaquetado (como JUnit 6.1.3) generan errores de compatibilidad/versión de clase sobre JDK 21.
- **Apache Maven:** **3.9 o superior**.
- *(Opcional)* **Docker y Docker Compose** para simular múltiples clientes aislados en red bridge (imágenes `eclipse-temurin:25-jre`).

Verifica tus herramientas antes de compilar:

```bash
java -version
mvn -version
```

---

## Compilación y Pruebas

Desde la raíz del repositorio:

```bash
# Ejecutar todas las pruebas unitarias y de concurrencia (12 clientes TCP simultáneos)
mvn clean test

# Generar los fat-JARs ejecutables de servidor, cliente TUI y cliente GUI
mvn clean package
```

Artefactos generados:
- `server/target/vacunas-server.jar`
- `client-gui/target/vacunas-client-gui.jar`
- `client-tui/target/vacunas-client-tui.jar`

---

## Ejecución en Linux

Los lanzadores compilan automáticamente el módulo si aún no existe el `.jar`.

### 1. Modo Local (`localhost`)

**Terminal 1 — Iniciar el Servidor Central:**
```bash
chmod +x scripts/run-server.sh scripts/run-client.sh
./scripts/run-server.sh --bind 0.0.0.0 --port 5050 --workers 8
```

**Terminal 2 — Iniciar Cliente GUI (exporta `_JAVA_AWT_WM_NONREPARENTING=1` para Wayland/Hyprland):**
```bash
./scripts/run-client.sh --gui --host 127.0.0.1 --port 5050 --theme mocha --name Maq1-GUI --work-date 15/10/2026
```

**Terminal 3 / 4 — Iniciar uno o varios Clientes TUI en paralelo:**
```bash
./scripts/run-client.sh --tui --host 127.0.0.1 --port 5050 --theme latte --name Maq2-TUI --work-date 15/10/2026
```

### 2. Red Local (LAN) en Linux

1. **Obtener la IP local del servidor** y verificar que está escuchando en el puerto `5050`:
   ```bash
   ip -4 addr show scope global
   ss -tulpn | grep 5050
   ```
2. **Abrir temporalmente el puerto `5050/tcp` en el firewall** (según tu distribución) y cerrarlo al terminar las pruebas:
   - **UFW (Ubuntu / Arch):**
     ```bash
     sudo ufw allow 5050/tcp
     # Al terminar las pruebas:
     sudo ufw delete allow 5050/tcp
     ```
   - **firewalld (Fedora / RHEL):**
     ```bash
     sudo firewall-cmd --add-port=5050/tcp
     # Al terminar las pruebas:
     sudo firewall-cmd --remove-port=5050/tcp
     ```
   - **iptables:**
     ```bash
     sudo iptables -I INPUT -p tcp --dport 5050 -j ACCEPT
     # Al terminar las pruebas:
     sudo iptables -D INPUT -p tcp --dport 5050 -j ACCEPT
     ```
3. **Conectar clientes desde otras máquinas de la red** usando la IP del servidor (ej. `192.168.1.50`):
   ```bash
   ./scripts/run-client.sh --gui --host 192.168.1.50 --port 5050 --theme mocha --name Cliente-LAN
   ./scripts/run-client.sh --tui --host 192.168.1.50 --port 5050 --theme latte --name Terminal-LAN
   ```
   > **Tip Wi-Fi en Linux:** Si ocurren *timeouts* TCP intermitentes entre laptops en Wi-Fi, desactiva temporalmente el ahorro de energía inalámbrico (`sudo iw dev <interfaz> set power_save off`) y evita redes con *AP Isolation* (usa un Hotspot directo entre los equipos si es necesario).

---

## Ejecución en Windows (PowerShell y CMD)

Se incluyen scripts equivalentes `.ps1` (PowerShell) y `.bat` (Símbolo del sistema).

> **Nota sobre PowerShell:** Si Windows restringe la ejecución de scripts locales, ejecuta previamente en tu sesión actual:
> ```powershell
> Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
> ```

### 1. Modo Local (`localhost`)

**Ventana 1 — Iniciar el Servidor Central:**
```powershell
# PowerShell
.\scripts\run-server.ps1 --bind 0.0.0.0 --port 5050 --workers 8
```
```bat
:: CMD
scripts\run-server.bat --bind 0.0.0.0 --port 5050 --workers 8
```

**Ventana 2 — Iniciar Cliente GUI:**
```powershell
# PowerShell
.\scripts\run-client.ps1 --gui --host 127.0.0.1 --port 5050 --theme mocha --name Maq1-GUI --work-date 15/10/2026
```
```bat
:: CMD
scripts\run-client.bat --gui --host 127.0.0.1 --port 5050 --theme mocha --name Maq1-GUI --work-date 15/10/2026
```

**Ventana 3 — Iniciar Cliente TUI:**
```powershell
# PowerShell
.\scripts\run-client.ps1 --tui --host 127.0.0.1 --port 5050 --theme latte --name Maq2-TUI --work-date 15/10/2026
```
```bat
:: CMD
scripts\run-client.bat --tui --host 127.0.0.1 --port 5050 --theme latte --name Maq2-TUI --work-date 15/10/2026
```

### 2. Red Local (LAN) en Windows

1. **Obtener la IPv4 del equipo servidor** y comprobar que Java escucha en el puerto `5050`:
   ```powershell
   ipconfig
   netstat -ano | findstr 5050
   ```
2. **Abrir temporalmente el puerto `5050/TCP` en Windows Defender Firewall** (en una terminal PowerShell como **Administrador**) y eliminarlo al concluir:
   ```powershell
   New-NetFirewallRule -DisplayName "Vacunas-TCP-5050" -Direction Inbound -Protocol TCP -LocalPort 5050 -Action Allow

   # Al finalizar las pruebas:
   Remove-NetFirewallRule -DisplayName "Vacunas-TCP-5050"
   ```
3. **Conectar los clientes desde otros equipos** indicando la IPv4 del servidor:
   ```powershell
   .\scripts\run-client.ps1 --gui --host 192.168.1.50 --port 5050 --theme mocha --name Maq2-Win
   ```

---

## Simulación Multi-Máquina con Docker Compose (Opcional)

Después de compilar (`mvn clean package`), puedes levantar el servidor y clientes TUI aislados en la red bridge `172.28.0.0/24`:

```bash
docker compose up --build -d server
docker compose --profile clients run --rm client-maq2
docker compose --profile clients run --rm client-maq3

# Apagar contenedores al terminar
docker compose down
```

---

## Formato del Archivo Semilla (`server/data/pacientes.txt`)

Cada línea representa un paciente con 4 campos separados por `;` y fechas estrictas `DD/MM/AAAA`:

```text
nombre; fecha_nacimiento; vacunas_aplicadas; vacunas_proximas
```

- Las listas vacías pueden aparecer en blanco o con `.` (por ejemplo: `Alma Sofia Torres; 08/01/2021; ; .`).
- Los nombres pueden incluir comas (por ejemplo: `Gael, Razo, Montanez`).
- Se incluye la fecha de trabajo recomendada **`15/10/2026`** para explorar los registros de octubre de 2026 incluidos en el conjunto de datos inicial.

---

## Documentación Entregable (`docs/`)

- [`docs/reporte_proyecto_final.pdf`](docs/reporte_proyecto_final.pdf) — Reporte técnico del proyecto final (arquitectura, Condiciones de Bernstein, DAGs, pseudocódigo `COBEGIN--COEND`, estructuras de datos, protocolo y pruebas).
- [`docs/especificacion_tecnica.pdf`](docs/especificacion_tecnica.pdf) — Especificación técnica de módulos, concurrencia, complejidad y almacenamiento.
- [`docs/manual_usuario.pdf`](docs/manual_usuario.pdf) — Manual de usuario para compilación, ejecución local/LAN y operación de GUI y TUI.
- [`docs/latex/`](docs/latex/) — Código fuente LaTeX (`.tex`) de los tres documentos entregables.
