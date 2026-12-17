package com.oldrack;

final class CatalogScript {
    static final String CLICK =
        "if(!window.oldRack){window.oldRack=true;window.addEventListener('click',function(e){"+
        "const a=e.target.closest('a[href]');if(!a)return;"+
        "const row=a.closest('tr,li,article')||a.parentElement;"+
        "const issue=row.querySelector('a[href*=\"/issue/\"]');"+
        "if(!/^\\/(issue|series)\\/[0-9]+/.test(a.pathname)&&!(issue&&a.closest('td')===issue.closest('td')))return;"+
        "let title=a.textContent.trim();"+
        "if(issue&&(!title||a.pathname.includes('/series/')))"+
        "title=(issue.closest('td')||issue).textContent.trim()||title;"+
        "if(!title)return;"+
        "e.preventDefault();e.stopImmediatePropagation();"+
        "location.href='https://search.invalid/?title='+encodeURIComponent(title.replace(/\\s+/g,' '));"+
        "},true);}";
}
