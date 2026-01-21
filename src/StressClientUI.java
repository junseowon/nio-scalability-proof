import javax.swing.*;
import java.awt.*;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SocketChannel;
import java.util.ArrayList;
import java.util.List;

public class StressClientUI extends JFrame {
    private JTextArea logArea;
    private List<SocketChannel> sockets = new ArrayList<>();

    public StressClientUI() {
        setTitle("부하 테스트 클라이언트");
        setSize(400, 300);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout());

        logArea = new JTextArea();
        logArea.setEditable(false);
        add(new JScrollPane(logArea), BorderLayout.CENTER);

        JPanel panel = new JPanel();
        JButton btnAdd100 = new JButton("접속자 +100명 투입");
        JButton btnAdd1000 = new JButton("접속자 +500명 투입");

        panel.add(btnAdd100);
        panel.add(btnAdd1000);
        add(panel, BorderLayout.SOUTH);

        // 버튼 이벤트
        btnAdd100.addActionListener(e -> addClients(100));
        btnAdd1000.addActionListener(e -> addClients(500));
    }

    private void addClients(int count) {
        new Thread(() -> {
            log("클라이언트 " + count + "명 생성 시작...");
            for (int i = 0; i < count; i++) {
                try {
                    // NIO SocketChannel 사용 (Non-blocking 모드 아님, 단순 연결용)
                    SocketChannel socket = SocketChannel.open();
                    socket.configureBlocking(true);
                    socket.connect(new InetSocketAddress("localhost", 5001));
                    sockets.add(socket);

                    // 연결 유지용 데이터 전송 (옵션)
                    // socket.write(ByteBuffer.wrap("Hello".getBytes()));
                } catch (IOException e) {
                    log("연결 실패: " + e.getMessage());
                }

                // UI 렉 방지용 약간의 딜레이
                if (i % 50 == 0) {
                    try { Thread.sleep(10); } catch (Exception e){}
                }
            }
            log("현재 내 컴퓨터에서 연결한 클라이언트 수: " + sockets.size() + "명");
        }).start();
    }

    private void log(String msg) {
        SwingUtilities.invokeLater(() -> {
            logArea.append(msg + "\n");
            logArea.setCaretPosition(logArea.getDocument().getLength());
        });
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new StressClientUI().setVisible(true));
    }
}