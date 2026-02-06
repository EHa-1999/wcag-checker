const path = require("path");
const HtmlWebpackPlugin = require("html-webpack-plugin");
const CopyWebpackPlugin = require("copy-webpack-plugin");

module.exports = {
    entry: {
        taskpane: path.resolve(__dirname, "../src/taskpane/taskpane.ts"),
        commands: path.resolve(__dirname, "../src/commands/commands.ts"),
    },
    output: {
        path: path.resolve(__dirname, "../dist"),
        filename: "[name].js",
        clean: true,
    },
    resolve: {
        extensions: [".ts", ".js"],
    },
    module: {
        rules: [
            {
                test: /\.ts$/,
                use: {
                    loader: "babel-loader",
                    options: {
                        presets: [
                            "@babel/preset-env",
                            "@babel/preset-typescript",
                        ],
                    },
                },
                exclude: /node_modules/,
            },
            {
                test: /\.css$/,
                use: ["style-loader", "css-loader"],
            },
            {
                test: /\.(png|jpg|jpeg|gif|svg|ico)$/,
                type: "asset/resource",
                generator: {
                    filename: "assets/[name][ext]",
                },
            },
        ],
    },
    plugins: [
        new HtmlWebpackPlugin({
            filename: "taskpane.html",
            template: path.resolve(__dirname, "../src/taskpane/taskpane.html"),
            chunks: ["taskpane"],
        }),
        new HtmlWebpackPlugin({
            filename: "commands.html",
            template: path.resolve(__dirname, "../src/commands/commands.html"),
            chunks: ["commands"],
        }),
        new CopyWebpackPlugin({
            patterns: [
                {
                    from: path.resolve(__dirname, "../src/assets"),
                    to: "assets",
                    noErrorOnMissing: true,
                },
            ],
        }),
    ],
};
