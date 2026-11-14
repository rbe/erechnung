import { cpSync, mkdirSync } from "node:fs";

mkdirSync("dist/shared/src", { recursive: true });
cpSync("../shared/src/validate.mjs", "dist/shared/src/validate.mjs");
cpSync("../shared/src/validate.d.mts", "dist/shared/src/validate.d.mts");
cpSync("../shared/openapi.json", "dist/shared/openapi.json");
