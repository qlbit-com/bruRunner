package com.qlbit.bruno;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.*;

public class BrunoParser
{
  private final Map<String,Object> context;

  public BrunoParser()
  {
    this( new HashMap<>() );
  }

  public BrunoParser( final Map<String,Object> context )
  {
    this.context = null != context ? context : new HashMap<>();
  }

  private String patchSource( String src )
  {
    final StringBuilder patched = new StringBuilder();
    int start, end=0;
    for(;;)
    {
      if( ( start = src.indexOf( "{{", end ) ) < 0 )
        break;
      patched.append( src, end, start );
      if( ( end = src.indexOf( "}}", start ) ) < 0 )
        break;
      final String name = src.substring( start + 2, end ).trim();
      final Object value = this.context.get( name );
      if( null == value )
        throw new RuntimeException( "missing context parameter: " + name );
      patched.append( value );
      end += 2;
    }
    patched.append( src, start < 0 ? end : start, src.length() );
    return ( patched.toString() );
  }

  public BrunoObject parse( final File file ) throws IOException
  {
    try( final FileInputStream fis = new FileInputStream( file ) )
    {
      return ( this.parse( new String( fis.readAllBytes() ) ) );
    }
  }

  public BrunoObject parse( final String bruText ) throws IOException
  {
    final String patched = this.patchSource( bruText.trim() );
    return ( new Session( patched ).parse() );
  }

  private static final class Session
  {
    private int idx;
    private final String src;

    private Session( final String src )
    {
      this.src = src;
    }

    public BrunoObject parse()
    {
      this.idx = 0;
      final BrunoObject result = new BrunoObject();
      while( true )
      {
        this.skipWhitespace();
        if( this.idx >= this.src.length() )
          break;
        final String key = this.parseName();
        this.skipWhitespace();
        if( key.endsWith( ":json" ) )
        { //parse json here
          result.put( key, this.parseText() );
          continue;
        }
        if( "body".equalsIgnoreCase( key ) )
        { //read body text here
          result.put( key, this.parseText() );
          continue;
        }
        if( "tests".equalsIgnoreCase( key ) || key.startsWith( "script:" ))
        { //read javascript code here
          result.put( key, this.parseText() );
          continue;
        }
        result.put( key, parseValue() );
      }
      return ( result );
    }

    private Object parseValue()
    {
      this.skipWhitespace();
      final char c = this.src.charAt( this.idx );

      if( '{' == c ) return ( this.parseObject() );
      if( '[' == c ) return ( this.parseArray() );
      if( c >= '0' && c <= '9' || '-' == c ) return ( this.parseNumber() );
      if( this.src.startsWith( "true", this.idx ) )  { this.idx += 4; return ( true ); }
      if( this.src.startsWith( "false", this.idx ) ) { this.idx += 5; return ( false ); }
      if( this.src.startsWith( "null", this.idx ) )  { this.idx += 4; return ( null ); }
      return ( this.parseString() );
    }

    private String parseName()
    {
      int start = this.idx;
      char c = this.src.charAt( this.idx );
      while( c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' ||
        c >= '0' && c <= '9' || '~' == c || ':' == c || '-' == c )
        c = this.src.charAt( ++this.idx );
      if( start == this.idx )
        throw new RuntimeException( "name expected" );
      if( this.src.charAt( this.idx - 1 ) == ':' )
        this.idx--;
      return ( this.src.substring( start, this.idx ) );
    }

    private String parseText()
    { //DP: todo: fix: arbitrary text will fail to process, like " ({--1 " because no matching }
      int start = this.idx;
      char c = this.src.charAt( this.idx );
      if( '{' != c )
        throw new RuntimeException( "bracket expected" );
      int num = 1;
      char quote = '\0';
      while( num > 0 )
      {
        c = this.src.charAt( ++this.idx );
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
      return ( this.src.substring( ++start, this.idx++ ) );
    }

    private String parseString()
    {
      int start = this.idx;
      for( char ch; this.idx < this.src.length() && '\n' != ( ch = this.src.charAt( this.idx ) ) && '\r' != ch; this.idx++ );
      return ( this.src.substring( start, this.idx ) );
    }

    private Number parseNumber()
    {
      int start = this.idx;
      while( this.idx < this.src.length() && "-0123456789.eE+".indexOf( this.src.charAt( this.idx ) ) >= 0 )
        this.idx++;
      String numStr = this.src.substring( start, this.idx );
      if( numStr.contains( "." ) || numStr.contains( "e" ) || numStr.contains( "E" ) )
        return ( Double.parseDouble( numStr ) );
      return ( Integer.parseInt( numStr ) );
    }

    private BrunoArray parseArray()
    {
      this.idx++; // Skip '['
      final BrunoArray result = new BrunoArray();
      this.skipWhitespace();
      if( this.src.charAt( this.idx ) == ']' )
      {
        this.idx++;
        return ( result );
      }

      while( true )
      {
        result.add( parseValue() );
        this.skipWhitespace();
        char c = this.src.charAt( this.idx++ );
        if( c == ']' )
          return ( result );
      }
    }

    private BrunoObject parseObject()
    {
      this.idx++; // Skip '{'
      final BrunoObject result = new BrunoObject();
      this.skipWhitespace();
      if( this.src.charAt( this.idx ) == '}' )
      {
        this.idx++;
        return ( result );
      }

      while( true )
      {
        this.skipWhitespace();
        String key = this.parseName();
        this.skipWhitespace();

        if( this.src.charAt( this.idx++ ) != ':' )
          throw new IllegalArgumentException( "Expected ':'" );
        result.put( key, this.parseValue() );
        this.skipWhitespace();

        char c = this.src.charAt( this.idx );
        if( c == '}' )
          break;
      }
      this.idx++;
      return ( result );
    }

    private void skipWhitespace()
    {
      while( this.idx < this.src.length() && " \t\n\r".indexOf( this.src.charAt( this.idx ) ) >= 0 )
        this.idx++;
    }
  }
}
