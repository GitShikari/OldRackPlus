package com.oldrack;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

public final class ComicProvider extends ContentProvider {
    static final String AUTH="com.oldrack.plus.files";
    static boolean valid(String name) {
        return name!=null && name.matches("[^/]+\\.("+Formats.EXT+")");
    }
    static String mime(String name) {
        return Formats.mime(name);
    }
    private File resolve(Uri u) {
        String name=u.getLastPathSegment();
        if(!AUTH.equals(u.getAuthority()) || u.getPathSegments().size()!=1 || !valid(name))
            throw new SecurityException("Invalid comic");
        File f=new File(getContext().getFilesDir(),name);
        try {
            if(!f.getCanonicalFile().equals(f) || !f.isFile()) throw new SecurityException("Missing comic");
        } catch(IOException e) { throw new SecurityException(e); }
        return f;
    }
    public boolean onCreate(){return true;}
    public String getType(Uri u){return mime(resolve(u).getName());}
    public ParcelFileDescriptor openFile(Uri u,String mode) throws FileNotFoundException {
        if(!"r".equals(mode)) throw new SecurityException("Read only");
        return ParcelFileDescriptor.open(resolve(u),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    public Cursor query(Uri u,String[] projection,String selection,String[] args,String order) {
        File f=resolve(u);
        if(projection==null) projection=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        MatrixCursor c=new MatrixCursor(projection);
        MatrixCursor.RowBuilder row=c.newRow();
        for(String col:projection) {
            if(OpenableColumns.DISPLAY_NAME.equals(col)) row.add(f.getName());
            else if(OpenableColumns.SIZE.equals(col)) row.add(f.length());
            else row.add(null);
        }
        return c;
    }
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
