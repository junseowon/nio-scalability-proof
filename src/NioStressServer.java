import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.AsynchronousChannelGroup;
import java.nio.channels.AsynchronousServerSocketChannel;
import java.nio.channels.AsynchronousSocketChannel;
import java.nio.channels.CompletionHandler;
import java.util.List;
import java.util.Vector;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public class NioStressServer {

    // 증명 포인트: 스레드 풀을 CPU 코어 수(보통 4~8개)로 고정
    private static final int WORKER_THREAD_COUNT = Runtime.getRuntime().availableProcessors();

    // 현재 접속자 수를 세기 위한 카운터
    private static AtomicInteger connectionCount = new AtomicInteger(0);
    private static List<AsynchronousSocketChannel> clientList = new Vector<>();

    public static void main(String[] args) throws Exception {
        // NIO 채널 그룹 생성 (스레드 풀 고정)
        AsynchronousChannelGroup channelGroup = AsynchronousChannelGroup.withFixedThreadPool(
                WORKER_THREAD_COUNT,
                Executors.defaultThreadFactory()
        );

        // 서버 소켓 열기
        AsynchronousServerSocketChannel serverSocket = AsynchronousServerSocketChannel.open(channelGroup);
        serverSocket.bind(new InetSocketAddress(5001));

        System.out.println("=== NIO 성능 증명 서버 시작 ===");
        System.out.println("할당된 고정 스레드 수: " + WORKER_THREAD_COUNT + "개");
        System.out.println("======================================");

        // [증명용 모니터링] 1초마다 현재 상태(접속자 수 vs 스레드 수) 출력
        new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(1000);
                    int activeThreads = Thread.activeCount();
                    int currentConnections = connectionCount.get();

                    System.out.printf("[증명 중] 현재 접속자: %5d명 | 사용 중인 총 스레드(JVM포함): %3d개\n",
                            currentConnections, activeThreads);

                } catch (InterruptedException e) {}
            }
        }).start();

        // 접속 수락 (비동기)
        serverSocket.accept(null, new CompletionHandler<AsynchronousSocketChannel, Void>() {
            @Override
            public void completed(AsynchronousSocketChannel client, Void attachment) {
                serverSocket.accept(null, this); // 다음 연결 대기

                connectionCount.incrementAndGet();
                clientList.add(client);

                // 메시지 수신 대기 (Echo)
                handleRead(client);
            }

            @Override
            public void failed(Throwable exc, Void attachment) { }
        });

        // 서버 유지
        System.in.read();
    }

    private static void handleRead(AsynchronousSocketChannel client) {
        ByteBuffer buffer = ByteBuffer.allocate(1024);
        client.read(buffer, buffer, new CompletionHandler<Integer, ByteBuffer>() {
            @Override
            public void completed(Integer result, ByteBuffer buf) {
                if (result == -1) {
                    closeClient(client);
                    return;
                }
                // 읽은 데이터는 무시하고 다시 읽기 대기 (부하 테스트용이므로 로직 최소화)
                buf.clear();
                client.read(buf, buf, this);
            }

            @Override
            public void failed(Throwable exc, ByteBuffer buf) {
                closeClient(client);
            }
        });
    }

    private static void closeClient(AsynchronousSocketChannel client) {
        try {
            connectionCount.decrementAndGet();
            clientList.remove(client);
            client.close();
        } catch (IOException e) { }
    }
}