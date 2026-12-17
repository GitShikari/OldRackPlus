package com.oldrack;

import org.junit.Test;

public class ReaderTest {
    private static final String[] ARGS = {};

    @Test public void catalogAndPages() throws Exception { Check.main(ARGS); }
    @Test public void archiveFormats() throws Exception { FormatCheck.main(ARGS); }
    @Test public void kindleText() throws Exception { KindleCheck.main(ARGS); }
    @Test public void fileSharing() { ShareCheck.main(ARGS); }
    @Test public void interruptedTransfers() throws Exception { FetchCheck.main(ARGS); }
}
