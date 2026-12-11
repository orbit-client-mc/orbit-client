# Orbit client para Minecraft 26.3

El cliente para Minecraft 26.3 (Fabric), con el mismo sistema de módulos e interfaz que el de 1.8.9. Es
una build de Gradle aparte de la del cliente 1.8.9.

## Compilar

Necesitas **JDK 25** y **JDK 21**: el código compartido de `common/` se compila con Java 21.

```powershell
cd mods-modern
.\gradlew build          # jar en build/libs/pvpclient-<versión>+mc26.3.jar
.\gradlew runClient      # cliente de desarrollo
```
