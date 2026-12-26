package io.leostrange.uvr;
import java.util.regex.*;
final class ReleaseVersion implements Comparable<ReleaseVersion>{
    final int[] parts;final boolean prerelease;final String suffix;
    private ReleaseVersion(int[] p,String s){parts=p;suffix=s;prerelease=!s.isEmpty();}
    static ReleaseVersion parse(String tag){
        Matcher m=Pattern.compile("^[vV]?(\\d+(?:\\.\\d+){1,3})(?:-([A-Za-z0-9][A-Za-z0-9.-]*))?$").matcher(tag==null?"":tag.trim());
        if(!m.matches())return null;
        try{String[] ss=m.group(1).split("\\.");int[] p=new int[4];for(int i=0;i<ss.length;i++)p[i]=Integer.parseInt(ss[i]);return new ReleaseVersion(p,m.group(2)==null?"":m.group(2));}catch(NumberFormatException e){return null;}
    }
    public int compareTo(ReleaseVersion b){for(int i=0;i<4;i++){int c=Integer.compare(parts[i],b.parts[i]);if(c!=0)return c;}return Boolean.compare(b.prerelease,prerelease);}
}
