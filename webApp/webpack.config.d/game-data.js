// Development server only: serves the git-ignored game-data/, so the app starts without asking.
// Never part of the distribution.
if (config.devServer) {
    // Else it listens on every network, and offers the game there.
    config.devServer.host = "localhost";
    const path = require("path");
    config.devServer.static = [].concat(config.devServer.static || [], {
        directory: path.resolve(__dirname, "../../../../game-data"),
        publicPath: "/game-data",
    });
}
