// The network diagnostics without the game (jitter, server tick rate, queue delays, the status ping and its
// texts): each client feeds them from its own packets and draws them its own way.
dependencies {
    api(project(":core"))
}
