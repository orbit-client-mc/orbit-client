// Apollo's messages read from the wire (own protobuf and JSON readers), their limits and the per-server opt-in list,
// without the game. Server waypoints feed the waypoints project.
dependencies {
    api(project(":core"))
    api(project(":waypoints"))
}
