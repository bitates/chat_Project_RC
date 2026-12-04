import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.charset.*;
import java.util.*;

public class ChatServer
{
  // A pre-allocated buffer for the received data
  static private final ByteBuffer buffer = ByteBuffer.allocate( 16384 );


  // Connected clients list
  static private final List<ClientState> clients = new ArrayList<>();

  // Decoder for incoming text -- assume UTF-8
  static private final Charset charset = Charset.forName("UTF8");
  static private final CharsetDecoder decoder = charset.newDecoder();


  static public void main( String args[] ) throws Exception {
    // Parse port from command line
    int port = Integer.parseInt( args[0] );
    
    try {
      // Instead of creating a ServerSocket, create a ServerSocketChannel
      ServerSocketChannel ssc = ServerSocketChannel.open();

      // Set it to non-blocking, so we can use select
      ssc.configureBlocking( false );

      // Get the Socket connected to this channel, and bind it to the
      // listening port
      ServerSocket ss = ssc.socket();
      InetSocketAddress isa = new InetSocketAddress( port );
      ss.bind( isa );

      // Create a new Selector for selecting
      Selector selector = Selector.open();

      // Register the ServerSocketChannel, so we can listen for incoming
      // connections
      ssc.register( selector, SelectionKey.OP_ACCEPT );
      System.out.println( "Listening on port "+port );

      while (true) {
        // See if we've had any activity -- either an incoming connection,
        // or incoming data on an existing connection
        int num = selector.select();

        // If we don't have any activity, loop around and wait again
        if (num == 0) {
          continue;
        }

        // Get the keys corresponding to the activity that has been
        // detected, and process them one by one
        Set<SelectionKey> keys = selector.selectedKeys();
        Iterator<SelectionKey> it = keys.iterator();
        while (it.hasNext()) {
          // Get a key representing one of bits of I/O activity
          SelectionKey key = it.next();

          // What kind of activity is it?
          if (key.isAcceptable()) {

            // It's an incoming connection.  Register this socket with
            // the Selector so we can listen for input on it
            Socket s = ss.accept();
            System.out.println( "Got connection from "+s );

            // Make sure to make it non-blocking, so we can use a selector
            // on it.
            SocketChannel sc = s.getChannel();
            sc.configureBlocking( false );

            ClientState cs = new ClientState(sc);
            clients.add(cs);
            sc.register( selector, SelectionKey.OP_READ, cs );

          } else if (key.isReadable()) {

            SocketChannel sc = null;

            try {

              // It's incoming data on a connection -- process it
              sc = (SocketChannel)key.channel();
              boolean ok = processInput( key );

              // If the connection is dead, remove it from the selector
              // and close it
              if (!ok) {
                key.cancel();

                Socket s = null;
                try {
                  s = sc.socket();
                  System.out.println( "Closing connection to "+s );
                  s.close();
                } catch( IOException ie ) {
                  System.err.println( "Error closing socket "+s+": "+ie );
                }
              }

            } catch( IOException ie ) {

              // On exception, remove this channel from the selector
              key.cancel();

              try {
                sc.close();
              } catch( IOException ie2 ) { System.out.println( ie2 ); }

              System.out.println( "Closed "+sc );
            }
          }
        }

        // We remove the selected keys, because we've dealt with them.
        keys.clear();
      }
    } catch( IOException ie ) {
      System.err.println( ie );
    }
  }


  // Just read the message from the socket and send it to stdout
  static private boolean processInput( SelectionKey key ) throws IOException {

    SocketChannel sc = (SocketChannel) key.channel();
    ClientState cs = (ClientState) key.attachment();

    // Read the message to the buffer
    buffer.clear();
    if (sc.read( buffer ) == -1) return false;
    buffer.flip();
    cs.buf.append(decoder.decode(buffer)); //converte bytes em textoe junta o texto no fim do buffer

    while (cs.buf.indexOf("\n") != -1){ //linha completa
      int end = cs.buf.indexOf("\n");
      String line = cs.buf.substring(0, end).replace("\r", "");
      cs.buf.delete(0, end+1); //tira linha do buffer
      if (!processLine(cs, line)) return false;
    }
    return true;
  } 

  static private boolean processLine(ClientState cs, String line) throws IOException {
    String[] p = line.split(" ", 3); ///priv: comando, nome e mensage é comando com mais partes = 3

     if (p[0].equals("/nick") && p.length == 2) {
        if (findNick(p[1]) != null || p[1].equals("")) { send(cs, "ERROR"); return true; }  

        String antigo = cs.name;
        cs.name = p[1];
        send(cs, "OK");

        if (cs.state.equals("novo")) cs.state = "fora"; //fora de uma sala
        else if (cs.state.equals("dentro")) sendRoom(cs.room, "NEWNICK " + antigo + " " + cs.name, cs);
      }

      else if (p[0].equals("/join") && p.length == 2) {
        if (cs.name == null || p[1].equals("") ) { send(cs, "ERROR"); return true; } 
        if (p[1].equals(cs.room)){send(cs, "OK"); return true; }
        if (cs.state.equals("dentro")) { 
          sendRoom(cs.room, "LEFT " + cs.name, cs); 
          cs.room = p[1];
          sendRoom(cs.room, "JOINED " + cs.name, cs);
          send(cs, "OK");
          return true; 
        } //dentro da sala

        cs.room = p[1];
        cs.state = "dentro"; //dentro da sala
        send(cs, "OK");
        sendRoom(cs.room, "JOINED " + cs.name, cs);


    }

    else if (p[0].equals("/leave") && p.length == 1) {
        if (!cs.state.equals("dentro")) { send(cs, "ERROR"); return true; } //dentro da sala

        sendRoom(cs.room, "LEFT " + cs.name, cs);
        cs.room = null;
        cs.state = "fora"; //fora da sala
        send(cs, "OK");
    }

    else if (p[0].equals("/bye") && p.length == 1) {
        send(cs, "BYE");
        if (cs.state.equals("dentro")) sendRoom(cs.room, "LEFT " + cs.name, cs);
        clients.remove(cs);
        return false;
    }
    
    else if (p[0].equals("/priv") && p.length == 3) {
        ClientState dest = findNick(p[1]);
        if (dest == null || dest.state.equals("novo") || cs.state.equals("novo")) { send(cs, "ERROR"); return true; } //nick não existe

        send(dest, "PRIVATE " + cs.name + " " + p[2]);
        send(cs, "OK");
    }




    // mensagem simples (não começa por "/" ou começa por "//")
    else if (!line.startsWith("/") || line.startsWith("//")) {
        if (!cs.state.equals("dentro")) { send(cs, "ERROR"); return true; } //dentro da sala
        if (line.startsWith("/")) line = line.substring(1);   // tira a / extra
        sendRoom(cs.room, "MESSAGE " + cs.name + " " + line, null);
    }
    else {
        send(cs, "ERROR");
    }
    return true;
}



  // devolve o cliente, ou null 
  static private ClientState findNick(String name) {
    for (ClientState client : clients)
        if (name.equals(client.name)) return client;
    return null;
  }


  // envia mensagem a todos na sala
  static private void sendRoom(String room, String msg, ClientState except) throws IOException {
    for (ClientState client : clients){
      if (room.equals(client.room) && client != except){
          send(client, msg);
      }
    }
  }

  // envia mensagem a 1 cliente
  static private void send(ClientState cs, String msg) throws IOException {
    ByteBuffer out = charset.encode(msg + "\n");
      while (out.hasRemaining()) cs.sc.write(out);
  }
}

class ClientState{  //guardar info sobre o cliente
  SocketChannel sc;
  String name = null;
  String room = null;
  String state = "novo"; //ligou-se mas n tem nome

  StringBuilder buf = new StringBuilder();

  ClientState(SocketChannel sc){
    this.sc = sc;
  }
}

