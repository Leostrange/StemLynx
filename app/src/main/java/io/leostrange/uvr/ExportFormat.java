package io.leostrange.uvr;
enum ExportFormat{
    WAV("WAV · без сжатия","wav","audio/wav",0),
    FLAC("FLAC · без потерь","flac","audio/flac",0),
    MP3_192("MP3 · 192 кбит/с","mp3","audio/mpeg",192),
    MP3_320("MP3 · 320 кбит/с","mp3","audio/mpeg",320);
    final String label,extension,mime;final int bitrate;
    ExportFormat(String label,String extension,String mime,int bitrate){this.label=label;this.extension=extension;this.mime=mime;this.bitrate=bitrate;}
    static ExportFormat at(int index){return index>=0&&index<values().length?values()[index]:WAV;}
    static String[] labels(){ExportFormat[] values=values();String[] out=new String[values.length];for(int i=0;i<out.length;i++)out[i]=values[i].label;return out;}
}
