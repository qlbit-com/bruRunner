package com.qlbit.bruno;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.*;

public class BrunoParser
{
  private int idx;
  private Map<String,Object> context;

  public BrunoParser( final Map<String,Object> context )
  {
    this.context = null != context ? context : new HashMap<>();
  }

  private String patchSource( String src )
  {
    StringBuilder patched = new StringBuilder();
    int start, end=0;
    for(;;)
    {
      if( ( start = src.indexOf( "{{", end ) ) < 0 )
        break;
      patched.append( src, end, start );
      if( ( end = src.indexOf( "}}", start ) ) < 0 )
        break;
      String name = src.substring( start + 2, end ).trim();
      Object value = context.get( name );
      if( null == value )
        throw new RuntimeException( "missing context parameter: " + name );
      patched.append( value );
      end += 2;
    }
    patched.append( src, start < 0 ? end : start, src.length() );
    return ( patched.toString() );
  }

  public BrunoObject parse( File file ) throws IOException
  {
    try( final FileInputStream fis = new FileInputStream( file ) )
    {
      return ( this.parse( new String( fis.readAllBytes() ) ) );
    }
  }

  public BrunoObject parse( String src )
  {
    src = this.patchSource( src );

    this.idx = 0;
    final BrunoObject map = new BrunoObject();
    while( true )
    {
      this.skipWhitespace( src );
      if( this.idx >= src.length() )
        break;
      String key = parseName( src );
      this.skipWhitespace( src );
      if( key.endsWith( ":json" ) )
      { //parse json here
        map.put( key, this.parseText( src ) );
        continue;
      }
      if( "body".equalsIgnoreCase( key ) )
      { //read body text here
        map.put( key, this.parseText( src ) );
        continue;
      }
      if( "tests".equalsIgnoreCase( key ) || key.startsWith( "script:" ))
      { //read javascript code here
        map.put( key, this.parseText( src ) );
        continue;
      }
      map.put( key, parseValue( src ) );
    }
    return ( map );
  }

  private Object parseValue( final String src )
  {
    this.skipWhitespace( src );
    char c = src.charAt( this.idx );

    if( '{' == c ) return ( this.parseObject( src ) );
    if( '[' == c ) return ( this.parseArray( src ) );
    if( c >= '0' && c<='9' || '-' == c ) return ( this.parseNumber( src ) );
    if( src.startsWith( "true", this.idx ) )  { this.idx += 4; return ( true ); }
    if( src.startsWith( "false", this.idx ) ) { this.idx += 5; return ( false ); }
    if( src.startsWith( "null", this.idx ) )  { this.idx += 4; return ( null ); }
    return ( this.parseString( src ) );
  }

  private String parseName( final String src )
  {
    int start = this.idx;
    char c = src.charAt( this.idx );
    while( c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' ||
           c >= '0' && c <= '9' || '~' == c || ':' == c || '-' == c )
      c = src.charAt( ++this.idx );
    if( start == this.idx )
      throw new RuntimeException( "name expected" );
    if( src.charAt( this.idx - 1 ) == ':' )
      this.idx--;
    return ( src.substring( start, this.idx ) );
  }

  private String parseText( final String src )
  { //DP: todo: fix: arbitrary text will fail to process, like " ({--1 " because no matching }
    int start = this.idx;
    char c = src.charAt( this.idx );
    if( '{' != c )
      throw new RuntimeException( "bracket expected" );
    int num = 1;
    char quote = '\0';
    while( num > 0 )
    {
      c = src.charAt( ++this.idx );
      if( '\''== c || '\"'== c )
      {
        if( c == quote )
          quote = '\0';
        else
          if( '\0' == quote )
            quote = c;
        continue;
      }
      if( '\0' != quote )
        continue;
      if( '{' == c )
        num++;
      else if( '}' == c )
        num--;
    }
    return ( src.substring( ++start, this.idx++ ) );
  }

  private String parseString( final String src )
  {
    int start = this.idx;
    char c = src.charAt( this.idx );
    while( c!='\n' && c!='\r' )
      c = src.charAt( ++this.idx );
    return ( src.substring( start, this.idx ) );
  }

  private Number parseNumber( final String src )
  {
    int start = this.idx;
    while( this.idx < src.length() && "-0123456789.eE+".indexOf( src.charAt( this.idx ) ) >= 0 )
      this.idx++;
    String numStr = src.substring( start, this.idx );
    if( numStr.contains( "." ) || numStr.contains( "e" ) || numStr.contains( "E" ) )
      return ( Double.parseDouble( numStr ) );
    return ( Integer.parseInt( numStr ) );
  }

  private BrunoArray parseArray( final String src )
  {
    this.idx++; // Skip '['
    final BrunoArray result = new BrunoArray();
    this.skipWhitespace( src );
    if( src.charAt( this.idx ) == ']' )
    {
      this.idx++;
      return ( result );
    }

    while( true )
    {
      result.add( parseValue( src ) );
      this.skipWhitespace( src );
      char c = src.charAt( this.idx++ );
      if( c == ']' )
        return ( result );
    }
  }

  private BrunoObject parseObject( final String src )
  {
    this.idx++; // Skip '{'
    final BrunoObject result = new BrunoObject();
    this.skipWhitespace( src );
    if( src.charAt( this.idx ) == '}' )
    {
      this.idx++;
      return ( result );
    }

    while( true )
    {
      this.skipWhitespace( src );
      String key = this.parseName( src );
      this.skipWhitespace( src );

      if( src.charAt( this.idx++ ) != ':' )
        throw new IllegalArgumentException( "Expected ':'" );
      result.put( key, parseValue( src ) );
      this.skipWhitespace( src );

      char c = src.charAt( this.idx );
      if( c == '}' )
        break;
    }
    this.idx++;
    return ( result );
  }

  private void skipWhitespace( final String src )
  {
    while( this.idx < src.length() && " \t\n\r".indexOf(src.charAt( this.idx ) ) >= 0 )
      this.idx++;
  }
}
