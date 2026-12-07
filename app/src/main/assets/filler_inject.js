window.__tmsFill = function (d) {
  try {
    var map = [["Item", d.item], ["PO", d.po], ["D/C", d.dc], ["QTY", d.qty]];
    var all = Array.prototype.slice.call(document.querySelectorAll("input,textarea"));
    var tag = function (el) { return (el.tagName || "").toLowerCase(); };
    var labels = Array.prototype.slice.call(document.querySelectorAll("label,div,span,td,th,b,strong,p"))
      .filter(function (el) { return el.querySelectorAll("*").length < 3; });
    var setVal = function (el, v) {
      var proto = tag(el) === "textarea" ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
      Object.getOwnPropertyDescriptor(proto, "value").set.call(el, v);
      el.dispatchEvent(new Event("input", { bubbles: true }));
      el.dispatchEvent(new Event("change", { bubbles: true }));
      el.dispatchEvent(new Event("blur", { bubbles: true }));
    };
    var done = [], miss = [];
    map.forEach(function (m) {
      var name = m[0], val = m[1];
      if (val === undefined || val === "") return;
      var cands = labels.filter(function (l) { return (l.textContent || "").trim() === name; });
      var target = null;
      // 取標籤之後第一個可編輯輸入框;同名標籤有多個(如上方唯讀的 QTY)時取最後一個符合者
      cands.forEach(function (l) {
        var next = all.filter(function (i) {
          if (!(l.compareDocumentPosition(i) & Node.DOCUMENT_POSITION_FOLLOWING)) return false;
          if (l.contains(i)) return false;
          var t = (i.type || "").toLowerCase();
          return !(t === "checkbox" || t === "radio" || t === "hidden" || t === "button");
        })[0];
        if (next && !next.readOnly && !next.disabled && next.offsetParent !== null) target = next;
      });
      if (target) { setVal(target, String(val)); done.push(name); } else miss.push(name);
    });
    var msg = "已填入:" + (done.join("、") || "無");
    if (miss.length) msg += "\n找不到欄位:" + miss.join("、") + "(請先打開 TMS 的彈窗)";
    alert(msg);
  } catch (e) { alert("填入失敗:" + e.message); }
};
