import java.io.*;
import java.net.*;
import java.util.*;
import java.awt.*;
import java.awt.event.*;
import javax.swing.*;


public class ChatClient {

    // Variáveis relacionadas com a interface gráfica --- * NÃO MODIFICAR *
    JFrame frame = new JFrame("Chat Client");
    private JTextField chatBox = new JTextField();
    private JTextArea chatArea = new JTextArea();
    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;
    // --- Fim das variáveis relacionadas coma interface gráfica

    // Se for necessário adicionar variáveis ao objecto ChatClient, devem
    // ser colocadas aqui

    private String server;
    private int port;

    
    // Método a usar para acrescentar uma string à caixa de texto
    // * NÃO MODIFICAR *
    public void printMessage(final String message) {
        chatArea.append(message);
    }

    
    // Construtor
    public ChatClient(String server, int port) throws IOException {

        // Inicialização da interface gráfica --- * NÃO MODIFICAR *
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        JPanel panel = new JPanel();
        panel.setLayout(new BorderLayout());
        panel.add(chatBox);
        frame.setLayout(new BorderLayout());
        frame.add(panel, BorderLayout.SOUTH);
        frame.add(new JScrollPane(chatArea), BorderLayout.CENTER);
        frame.setSize(500, 300);
        frame.setVisible(true);
        chatArea.setEditable(false);
        chatBox.setEditable(true);
        chatBox.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                try {
                    newMessage(chatBox.getText());
                } catch (IOException ex) {
                } finally {
                    chatBox.setText("");
                }
            }
        });
        frame.addWindowListener(new WindowAdapter() {
            public void windowOpened(WindowEvent e) {
                chatBox.requestFocusInWindow();
            }
        });
        // --- Fim da inicialização da interface gráfica
        this.server = server;
        this.port = port;
        // Se for necessário adicionar código de inicialização ao
        // construtor, deve ser colocado aqui
    }


    private String format(String line) {
        String[] p = line.split(" ", 3);
        switch (p[0]) {
            case "MESSAGE": return p.length == 3 ? p[1] + ": " + p[2] : line;
            case "NEWNICK": return p.length >= 3 ? p[1] + " mudou de nome para " + p[2] : line;
            case "JOINED":  return p.length >= 2 ? p[1] + " entrou na sala" : line;
            case "LEFT":    return p.length >= 2 ? p[1] + " saiu da sala" : line;
            case "PRIVATE": return p.length == 3 ? "ms privada de " + p[1] + ": " + p[2] : line;
            case "OK":      return "Comando executado com sucesso";
            case "ERROR":   return "Erro: comando inválido";
            case "BYE":     return "Até à próxima!";
            default:        return line;
        }
    }


    // Método invocado sempre que o utilizador insere uma mensagem
    // na caixa de entrada
    public void newMessage(String message) throws IOException {

    	if (message.equals("")) return;

        if (message.startsWith("/")) {
            String first = message.split(" ")[0];
            boolean isCommand = first.equals("/nick") 
                                || first.equals("/join")
                                || first.equals("/leave")
                                || first.equals("/bye")
                                || first.equals("/priv");
            
            if (!isCommand) {
                message = "/" + message;
    
            }
        }
        out.print(message + "\n"); 
		out.flush();
        

    }

    
    // Método principal do objecto
    public void run() throws IOException {
        
        socket = new Socket(server, port);
        out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), "UTF-8"));
        in = new BufferedReader(new InputStreamReader(socket.getInputStream(), "UTF-8"));

        

        String line; 
        while ((line = in.readLine()) != null) { 
        	final String m = line;
        	printMessage( format(m) + "\n");
            if (line.equals("BYE")) {
                break;
            }
        } 

        socket.close();
        System.exit(0);
    }
    

    // Instancia o ChatClient e arranca-o invocando o seu método run()
    // * NÃO MODIFICAR *
    public static void main(String[] args) throws IOException {
        ChatClient client = new ChatClient(args[0], Integer.parseInt(args[1]));
        client.run();
    }

}

