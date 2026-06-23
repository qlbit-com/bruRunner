package com.qlbit.bruno;

import java.io.File;
import java.io.IOException;
import java.net.http.HttpResponse;

public class Main
{
  public static void main( String[] args ) throws IOException, InterruptedException
  {
    String userDefaults = """
      defaults {
        protocol: http
        host: localhost
        port: 8080
        user: hdi2h23d23--11super-secret2312-3123n21u12
      }
    """;
    BrunoObject defaults = new BrunoParser( null ).parse( userDefaults );
    BrunoParser parser = new BrunoParser( defaults.getValue( "/defaults" ) );
    BrunoObject bruno = parser.parse( new File( "file.bru" ) );

    System.out.println( bruno );

    System.out.println( (String)bruno.getValue( "/post/url" ) );
    System.out.println( (String)bruno.getValue( "/headers/Content{-Type}" ) );

    BrunoObject newParams = parser.parse( """
        params:query {
          type: foo
          id: bar
        }
        body {
          whatever: foo
        }
      """ );
    bruno.putAll( newParams );
    System.out.println( bruno );

    HttpResponse<String> response = bruno.sendRequest();
    System.out.println( response.statusCode() );
    System.out.println( response.body() );
  }
}