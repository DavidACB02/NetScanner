# NetScanner · Explorador de red local en JavaFX

![Java](https://img.shields.io/badge/Java-21-orange) ![JavaFX](https://img.shields.io/badge/JavaFX-21-blue) ![Maven](https://img.shields.io/badge/Maven-build-C71A36)

Aplicación de escritorio que hice para ver de un vistazo qué dispositivos hay conectados a una red local: su IP, su MAC, el nombre del equipo y el fabricante. Nace de mi trabajo como administrador de sistemas, donde constantemente necesitaba localizar equipos, cámaras o antenas en la red sin tener que tirar de comandos sueltos.

## Funcionalidades

| Pestaña | Qué hace |
|---|---|
| **Tabla ARP** | Muestra la tabla ARP del equipo al arrancar, con botón de refresco. |
| **Escanear subred** | Escanea una subred en formato CIDR (por ejemplo `192.168.1.0/24`). Usa nmap si está instalado y, si no, un barrido de ping con 50 hilos en paralelo. Muestra IP, MAC, hostname, latencia y fabricante. |
| **Buscar MAC** | Localiza una MAC concreta: primero en la tabla ARP y, si no aparece, con un escaneo completo. |
| **Historial** | Guarda los últimos 50 escaneos en `~/.netscanner/history.json`. |

Tiene tema claro y oscuro, y puede instalar nmap de forma automática desde la web oficial.

## Tecnologías

Java 21, JavaFX 21, Maven, nmap, concurrencia con `ExecutorService` y persistencia en JSON.

## Cómo ejecutarlo

Necesitas Java 21 (JDK) y Maven.

```bash
mvn clean package
java -jar target/netscanner-1.0.0.jar
# o directamente:
mvn javafx:run
```

En Windows también puedes usar `lanzar.bat`.

## Notas técnicas

- Las MAC solo se ven dentro de tu propia subred; más allá del router solo aparece la MAC del router.
- Para subredes grandes (/16 o más) el barrido de ping puede tardar varios minutos.
- Instalar nmap puede pedir permisos de administrador.

## Autor

**David Alberto Cruz Barranco** · Técnico Superior en ASIR y DAM · Córdoba
