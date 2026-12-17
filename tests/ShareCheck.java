package com.oldrack;
class ShareCheck {
    public static void main(String[] args) {
        assert ComicProvider.valid("Marvel Comics #1 (2).cbz");
        assert ComicProvider.valid("Issue.cbr");
        assert !ComicProvider.valid("../test.pdf");
        assert !ComicProvider.valid("incoming.part");
        assert !ComicProvider.valid(null);
        assert ComicProvider.mime("book.pdf").equals("application/pdf");
        assert ComicProvider.mime("book.cbz").endsWith("+zip");
        System.out.println("Share checks passed");
    }
}
