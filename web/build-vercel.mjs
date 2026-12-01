process.env.DISCORD_PRESENCE="1";process.env.BITCHORD_DISCORD_PRESENCE="1";
import{execSync}from"node:child_process";import fs from"node:fs";import path from"node:path";execSync("pnpm --dir extension zip",{stdio:"inherit"});execSync("pnpm --dir app build",{stdio:"inherit"});const zip=fs.readdirSync("extension/.output").find(f=>f.endsWith("-chrome.zip"));const src=path.join("extension/.output",zip);for(const r of["zen-extension-chrome.zip","zen-extension.zip","downloads/zen-extension-chrome.zip"]){const dest=path.join("app/dist",r);fs.mkdirSync(path.dirname(dest),{recursive:true});fs.copyFileSync(src,dest);console.log("Copied ->",dest);}

// zen-sync-zip
{
  const fs = await import("node:fs");
  const path = await import("node:path");
  const url = await import("node:url");
  const webDir = path.dirname(url.fileURLToPath(import.meta.url));
  const outDir = path.join(webDir, "extension", ".output");
  const distDir = path.join(webDir, "app", "dist");
  if (fs.existsSync(outDir) && fs.existsSync(distDir)) {
    const zip = fs.readdirSync(outDir).find((f) => f.endsWith(".zip") && !f.includes("sources"));
    if (zip) {
      for (const name of ["zenextension-0.4.4-chrome.zip","zen-extension.zip","zen-extension-chrome.zip","zen-extension-firefox.zip"]) {
        fs.copyFileSync(path.join(outDir, zip), path.join(distDir, name));
      }
    }
  }
}
