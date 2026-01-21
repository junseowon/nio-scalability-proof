import java.io.IOException;
import java.io.InputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicInteger;

public class BioStressServer {

    // 현재 접속자 수를 세기 위한 카운터
    private static AtomicInteger connectionCount = new AtomicInteger(0);

    public static void main(String[] args) throws IOException {
        // 블로킹 방식 서버 소켓 (BIO)
        ServerSocket serverSocket = new ServerSocket(5001);

        System.out.println("=== BIO (Blocking I/O) 성능 증명 서버 시작 ===");
        System.out.println("특징: 접속자 1명당 스레드 1개를 생성합니다.");
        System.out.println("==============================================");

        // [증명용 모니터링] 1초마다 현재 상태(접속자 수 vs 스레드 수) 출력
        new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(1000);
                    int activeThreads = Thread.activeCount();
                    int currentConnections = connectionCount.get();

                    // NIO 때와 다르게 스레드 숫자가 미친듯이 올라가는 것을 확인
                    System.out.printf("[BIO 증명] 현재 접속자: %5d명 | 사용 중인 총 스레드: %4d개\n",
                            currentConnections, activeThreads);

                } catch (InterruptedException e) {}
            }
        }).start();

        // 접속 수락 루프
        while (true) {
            // accept(): 클라이언트가 올 때까지 여기서 '멈춰' 있음 (Blocking)
            Socket clientSocket = serverSocket.accept();

            connectionCount.incrementAndGet();

            // 핵심 문제점: 클라이언트 1명당 스레드 1개 생성 (Thread-Per-Request)
            // 접속자가 1000명이면 스레드도 1000개가 생성
            new Thread(() -> handleClient(clientSocket)).start();
        }
    }

    // 클라이언트와 통신하는 메소드
    private static void handleClient(Socket socket) {
        try (InputStream in = socket.getInputStream()) {
            byte[] buffer = new byte[1024];
            while (true) {
                // read(): 데이터가 올 때까지 스레드는 여기서 '멈춰' 있음 (Blocking)
                // 즉, 이 스레드는 아무 일도 안 하면서 메모리만 차지하고 대기
                int read = in.read(buffer);
                if (read == -1) break; // 연결 끊김
            }
        } catch (IOException e) {
            // 연결 종료 처리
        } finally {
            try {
                connectionCount.decrementAndGet();
                socket.close();
            } catch (IOException e) {}
        }
    }
}