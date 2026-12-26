package io.leostrange.uvr;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;
/** Exposes only the verified update APK, with a temporary read grant. */
public final class UpdateProvider extends ContentProvider{
    static final String NAME="stemlynx-update.apk";
    static File file(Context c){return new File(new File(c.getCacheDir(),"updates"),NAME);}
    static Uri uri(Context c){return Uri.parse("content://"+c.getPackageName()+".fileprovider/"+NAME);}
    private File checked(Uri u)throws FileNotFoundException{if(!uri(getContext()).equals(u))throw new FileNotFoundException();File f=file(getContext());if(!f.isFile())throw new FileNotFoundException();return f;}
    public boolean onCreate(){return true;}
    public String getType(Uri u){return uri(getContext()).equals(u)?"application/vnd.android.package-archive":null;}
    public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{if(!"r".equals(mode))throw new FileNotFoundException();return ParcelFileDescriptor.open(checked(u),ParcelFileDescriptor.MODE_READ_ONLY);}
    public Cursor query(Uri u,String[] projection,String selection,String[] args,String sort){
        File f;try{f=checked(u);}catch(FileNotFoundException e){return null;}
        String[] columns=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
        MatrixCursor c=new MatrixCursor(columns);Object[] values=new Object[columns.length];
        for(int i=0;i<columns.length;i++){if(OpenableColumns.DISPLAY_NAME.equals(columns[i]))values[i]=NAME;else if(OpenableColumns.SIZE.equals(columns[i]))values[i]=f.length();}
        c.addRow(values);return c;
    }
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
