package com.qlbit.bruno;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

public interface Bruno
{
  public static final Object DEFAULT = new Object();
  public default <T> T getValue( String path )
  {
    return this.getValue( path, null );
  }
  //DP: path is "/headers/Content-Type" or "/body{:json}"
  //DP:   where ":json" is optional, two attempts will be made: "body" and "body:json"
  //DP:   if no success default value will be returned.
  public default <T> T getValue( String path, T defaultValue )
  {
    Object bruno = this;
    int start, end=0;
    CNT:for(;;)
    {
      if( ( start = path.indexOf( '/', end ) ) < 0 )
        break;
      if( ( end = path.indexOf( '/', ++start ) ) < 0 )
        end = path.length();
      String token = path.substring( start, end ).trim();
      if( 0 == token.length() )
        continue ;
      if( bruno instanceof List )
      {
        List list = (List)bruno;
        int index;
        try { index = Integer.parseInt( token ); }
        catch( Throwable th ) { throw new RuntimeException( "int expected: " + token ); }
        if( index < 0 || index >= list.size() )
          return ( defaultValue );
        bruno = list.get( index );
        continue;
      }
      if( bruno instanceof Map )
      {
        String[] opts = token.split( "[\\s,{}]+" ); //DP: splits "aaa { bbb , ccc, ddd }" to ["aaa", "bbb", "ccc", "ddd"]
        Map map = (Map)bruno;
        if( DEFAULT != ( bruno = map.getOrDefault( opts[ 0 ], DEFAULT ) ) )
          continue;
        for( int index = 1; index < opts.length; index++ )
          if( DEFAULT != ( bruno = map.getOrDefault( opts[ 0 ] + opts[ index ], DEFAULT ) ) )
            break CNT;
        return ( defaultValue );
      }
      return ( defaultValue );
    }
    return ( (T)bruno );
  }

  public default HttpResponse<String> sendRequest() throws IOException, InterruptedException
  {
    return ( this.sendRequest( HttpResponse.BodyHandlers.ofString() ) );
  }

  public default <T> HttpResponse<T> sendRequest( HttpResponse.BodyHandler<T> bodyHandler ) throws IOException, InterruptedException
  {
    HttpRequest.Builder requestBuilder = HttpRequest.newBuilder();
    Object headers = this.getValue( "/headers" );
    if( headers instanceof Map )
      for( final Map.Entry<String,String> entry : ((Map<String,String>)headers).entrySet() )
        requestBuilder = requestBuilder.setHeader( entry.getKey(), entry.getValue() );
    Object method;
    if( ( method = this.getValue( "/get", null ) ) instanceof Map )
    {
      requestBuilder = requestBuilder.GET();
    }
    else if( ( method = this.getValue( "/put", null ) ) instanceof Map )
    {
      Object payload = this.getValue( "/body" );
      HttpRequest.BodyPublisher publisher = null != payload ?
        HttpRequest.BodyPublishers.ofString( payload.toString() ):
        HttpRequest.BodyPublishers.noBody();
      requestBuilder = requestBuilder.PUT( publisher );
    }
    else if( ( method = this.getValue( "/post", null ) ) instanceof Map )
    {
      Object payload = this.getValue( "/body" );
      HttpRequest.BodyPublisher publisher = null != payload ?
        HttpRequest.BodyPublishers.ofString( payload.toString() ):
        HttpRequest.BodyPublishers.noBody();
      requestBuilder = requestBuilder.POST( publisher );
    }
    else if( ( method = this.getValue( "/delete", null ) ) instanceof Map )
    {
      requestBuilder = requestBuilder.DELETE();
    }
    if( !( method instanceof BrunoObject ) )
      throw new RuntimeException( "unknown method" );

    Object url = ((BrunoObject)method).getValue( "/url" );
    if( url instanceof String )
    {
      String str = (String)url;
      Object queryParams = this.getValue( "/params{:query}" );
      if( queryParams instanceof Map )
      {
        int qMark = str.indexOf( '?' );
        if( qMark > 0 )
          str = str.substring( 0, qMark );
        char separator = '?';
        boolean urlEncode = this.getValue( "/settings/encodeUrl", true );
        Function<String,String> encoder = urlEncode ? URLEncoder::encode : String::toString;
        for( final Map.Entry<String,Object> entry : ((Map<String,Object>)queryParams).entrySet() )
        {
          if( entry.getKey().startsWith( "~" ) )
            continue;
          str += separator + encoder.apply( entry.getKey() );
          if( null != entry.getValue() )
            str += '=' + encoder.apply( String.valueOf( entry.getValue() ) );
          separator = '&';
        }
      }
      requestBuilder = requestBuilder.uri( URI.create( str ) );
    }
    else
      throw new RuntimeException( "undefined url" );

    HttpClient.Builder clientBuilder = HttpClient.newBuilder();
    Object value = this.getValue( "/settings/timeout" );
    if( value instanceof Integer )
      clientBuilder.connectTimeout( Duration.ofSeconds( (int)value ) );

    try( final HttpClient client = clientBuilder.build() )
    {
      HttpRequest request = requestBuilder.build();
      return ( client.send( request, bodyHandler ) );
    }
  }
}
