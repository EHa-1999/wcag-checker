const { merge } = require("webpack-merge");
const common = require("./webpack.common.js");
const path = require("path");
const fs = require("fs");

module.exports = merge(common, {
    mode: "development",
    devtool: "source-map",
    devServer: {
        static: {
            directory: path.resolve(__dirname, "../dist"),
        },
        port: 3000,
        https: true,
        headers: {
            "Access-Control-Allow-Origin": "*",
        },
        hot: true,
    },
});
