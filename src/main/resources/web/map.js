// BlueMap loads registered scripts relative to the web root, including subpath installs.
(() => {
  function mount() {
    /* button visibility */
    if (document.getElementById("tradedirectory-link")) return;
    let bar = document.getElementById("bluemap-directories");
    if (!bar) {
      bar = document.createElement("nav");
      bar.id = "bluemap-directories";
      bar.setAttribute("aria-label", "Map directories");
      bar.style.cssText = "position:fixed;bottom:48px;left:14px;z-index:20;display:flex;gap:4px;flex-wrap:wrap;max-width:calc(100% - 28px);box-sizing:border-box";
      document.body.append(bar);
    }
    const link = document.createElement("a");
    link.id = "tradedirectory-link";
    link.href = "tradedirectory/trades.html";
    link.textContent = "Trade directory";
    link.target = "_blank";
    link.rel = "noopener";
    link.style.cssText = "background:#262423f5;color:#a0e080;padding:10px 12px;font:600 14px system-ui;text-decoration:none;max-width:100%;box-sizing:border-box;overflow-wrap:anywhere;box-shadow:inset 0 3px #ffffff25,inset 0 -4px #0003,0 3px #080707";
    bar.prepend(link);
  }
  if (document.body) mount();
  else document.addEventListener("DOMContentLoaded", mount, {once: true});
})();
(()=>{
 const css=document.createElement('style');
 const icon=paths=>'url("data:image/svg+xml,'+encodeURIComponent('<svg xmlns="http://www.w3.org/2000/svg" width="50" height="50" viewBox="0 0 50 50"><path fill="#142527" stroke="#fff3ca" stroke-width="2" d="M10 3h30q4 0 4 4v26q0 4-4 4h-9l-6 8-6-8h-9q-4 0-4-4V7q0-4 4-4z"/>'+paths+'</svg>')+'")';
 const stall=icon('<path fill="#dba467" d="M12 16h3v13h20V16h3v17H12z"/><path fill="#fff2d3" d="M14 8h22l4 9v4H10v-4z"/><path fill="#e55644" d="M14 8h4l-2 9v4h-6v-4zm8 0h6v13h-6zm10 0h4l4 9v4h-6v-4z"/><path fill="#f8c078" d="M10 27h30v3H10z"/><path fill="#59e5a8" d="M18 23h5v4h-5zm9 0h5v4h-5z"/>');
 const face=icon('<path fill="#c3885e" d="M13 7h24v25H13z"/><path fill="#945c42" d="M13 28h24v4H13zm11-8h6v10h-6z"/><path fill="#412d27" d="M15 14h20v4H15z"/><path fill="#fff" d="M15 18h7v4h-7zm13 0h7v4h-7z"/><path fill="#128455" d="M18 18h4v4h-4zm10 0h4v4h-4z"/><path fill="#e5ac74" d="M22 19h6v10h-6z"/>');
 const links='a:is([href*="tradedirectory/trades.html#"])';
 css.textContent=`
 .bm-marker-html:has(a[href*="tradedirectory/trades.html#s"]) > img.bm-marker-poi-icon {content:${stall}}
 .bm-marker-html:has(a[href*="tradedirectory/trades.html#v"]) > img.bm-marker-poi-icon {content:${face}}
 .bm-marker-html:has(${links}) .bm-marker-poi-label {
   translate:0 -30px; width:max-content; max-width:240px; pointer-events:none!important;
 }
 .bm-marker-html:is(:hover,.bm-marker-highlight,:focus-within):has(${links}) {z-index:9999!important}
 .bm-marker-html:is(:hover,.bm-marker-highlight,:focus-within) .bm-marker-poi-label:has(${links}) {
   pointer-events:auto!important; opacity:1!important; visibility:visible!important;
 }
 .bm-marker-html:is(:hover,.bm-marker-highlight,:focus-within) .bm-marker-poi-label ${links} {
   pointer-events:auto!important;display:inline-block;padding:6px 10px;cursor:pointer;text-decoration:underline;
 }`;
 document.head.append(css);
 for(const event of ['pointerdown','mousedown','touchstart','click'])document.addEventListener(event,e=>{
  if(e.target.closest?.('.bm-marker-poi-label '+links))e.stopPropagation();
 },true);
})();
