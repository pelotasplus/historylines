// Else webpack puts in the place of skiko.mjs on this computer.
config.plugins.push(new (require("webpack").DefinePlugin)({
    "import.meta": "({ url: document.baseURI })",
    "import.meta.url": "document.baseURI",
}));
