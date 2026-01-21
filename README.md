# Java Network Architecture Benchmark: BIO vs. NIO Scalability Analysis

![Java](https://img.shields.io/badge/Java-21%2B-orange?style=flat-square)
![Architecture](https://img.shields.io/badge/Architecture-Event--Driven-blue?style=flat-square)
![Focus](https://img.shields.io/badge/Focus-Scalability%20Proof-red?style=flat-square)

## 1. 개요

본 프로젝트는 대규모 트래픽 처리가 요구되는 실시간 채팅 서버 환경을 가정하여, 전통적인 **Blocking I/O (BIO)** 방식과 **Non-Blocking I/O (NIO)** 방식의 성능 및 리소스 효율성 차이를 실증적으로 검증하기 위한 프로젝트이다.

단순한 기능 구현을 넘어, 동시 접속자(Concurrent Connections)가 수만 명 단위로 증가할 때 **서버의 스레드(Thread) 생성 패턴과 메모리 점유율 변화**를 측정하고, 이를 통해 **Event-Driven Architecture**의 기술적 우위를 증명하는 데 목적을 둔다.

---

## 2. 문제 인식 및 배경

* **Legacy Model (BIO):** `java.io` 패키지 기반의 `Thread-per-Request` 모델을 사용한다. 클라이언트 접속 1건당 스레드 1개를 생성하므로, 접속자가 늘어날수록 **Context Switching 비용 폭증** 및 **메모리 고갈(OOM)** 위험이 존재한다.
* **Target Model (NIO):** `java.nio` 패키지의 `Selector`와 `AsynchronousChannel`을 활용한 비동기 모델이다. 고정된 수의 스레드(Fixed Thread Pool)만으로 다수의 연결을 처리하여 리소스 낭비를 최소화한다.
* **가설 (Hypothesis):** NIO 방식을 적용하면 접속자가 급증하더라도 스레드 개수는 일정하게 유지되어 시스템 안정성을 확보할 수 있을 것이다.

---

## 3. 테스트 환경 및 시나리오 (Test Environment)

### 3.1 시스템 환경
* **Language:** Java 21
* **IDE:** IntelliJ IDEA
* **OS:** Windows 10/11 (Client Port Limit 환경)
* **Monitoring Tools:** Windows Task Manager, Java VisualVM

### 3.2 구현 상세 비교
| 구분 | BIO Server (`BioStressServer`) | NIO Server (`NioStressServer`) |
| :--- | :--- | :--- |
| **통신 방식** | `java.io.ServerSocket` (Blocking) | `java.nio.channels.AsynchronousServerSocketChannel` (AIO) |
| **스레드 모델** | **Unbounded (무제한 생성)** | **Fixed Thread Pool (CPU 코어 수 기반)** |
| **처리 방식** | 접속자 1명당 스레드 1개 독점 | 이벤트(I/O) 발생 시에만 스레드 할당 |

### 3.3 부하 테스트 시나리오
1.  **Server Setup:** BIO와 NIO 서버를 각각 구동하여 대기 상태 유지.
2.  **Load Injection:** 커스텀 제작한 `StressClientUI` (Java Swing)를 통해 대량의 소켓 연결 시도.
3.  **Stress Condition:** 클라이언트 OS의 임시 포트(Ephemeral Port)가 고갈될 때까지(약 15,000+ Connection) 부하를 지속적으로 주입.
4.  **Observation:** 접속자 수 증가에 따른 서버 프로세스의 **활성 스레드(Active Threads) 개수 변화**를 추적.

---

## 4. 실험 결과 (Benchmark Results)

### 4.1 BIO (Blocking I/O) 테스트 결과
* **현상:** 접속자가 증가함에 따라 서버의 스레드 개수가 **1:1 비율로 정비례(Linear)**하여 폭증함.
* **수치:** 동시 접속자 **15,589명** 도달 시, 활성 스레드 **15,592개** 기록.
* **문제점:** 스레드 1개당 스택 메모리를 점유하므로, 단순 계산으로도 약 15GB 이상의 메모리 할당이 시도됨. 이는 서버의 응답 지연 및 OOM(Out Of Memory)의 직접적 원인이 됨.

> **[증거 자료 1: BIO 서버 스레드 폭증]**
>
> <img width="683" height="167" alt="스크린샷 2026-01-21 163841" src="https://github.com/user-attachments/assets/871e185e-5b2e-4e17-9eb8-9ca1863a8ba4" />

> *(위 스크린샷에서 접속자 수와 스레드 수가 동일하게 증가하는 것을 확인할 수 있음)*

### 4.2 NIO (Non-Blocking I/O) 테스트 결과
* **현상:** 접속자가 15,000명을 넘어서도 스레드 개수는 **초기 설정값(약 12~15개)에서 변동 없음.**
* **수치:** 동시 접속자 **15,581명** 도달 시, 활성 스레드 **35개** 유지 (JVM 기본 스레드 포함).
* **안정성:** 메모리 사용량이 거의 일정하며, 불필요한 스레드 생성 비용이 제거됨.

> **[증거 자료 2: NIO 서버 스레드 안정화]**
>
> <img width="740" height="163" alt="스크린샷 2026-01-21 163508" src="https://github.com/user-attachments/assets/15edc418-97ae-48d0-9f07-16f8d986b34e" />

> *(접속자는 1.5만 명이나, 스레드 개수는 12개로 고정되어 있음을 확인)*

### 4.3 한계점 분석
테스트 진행 중 약 **15,580 연결** 시점에서 클라이언트 측에 다음과 같은 에러가 발생하며 테스트가 중단됨.
```text
java.net.SocketException: No buffer space available (maximum connections reached?): connect
```
* **원인 분석:** 이는 서버의 성능 한계가 아니라, 부하를 발생시키는 클라이언트 OS(Windows)의 가용 임시 포트(Ephemeral Ports)가 모두 소진되어 발생한 현상이다.

* **기술적 의의:** OS의 물리적 자원 한계까지 부하를 주었음에도, NIO 서버는 리소스 고갈 없이 안정적인 상태를 유지했음을 반증한다.

## 5. 결론 및 인사이트
본 실험을 통해 다음과 같은 기술적 인사이트를 도출하였다.

* **아키텍처의 승리:** 대규모 연결 유지(Keep-Alive)가 필요한 서비스에서는 BIO 방식이 부적합하며, NIO 방식이 필수적임을 정량적 데이터로 증명함.

* **리소스 효율성 극대화:** NIO는 BIO 대비 스레드 자원을 약 1/1000 수준으로 절약하면서 동일한 수의 연결을 처리할 수 있었음.

* **확장성(Scalability):** NIO 방식은 하드웨어 스펙이 허용하는 한 수십만 개의 연결도 적은 수의 스레드로 처리가 가능한 구조임을 확인.

* **Full-Stack Network 이해:** 소켓 연결 시 단순히 서버 애플리케이션의 튜닝뿐만 아니라, 클라이언트 및 OS 커널 레벨의 TCP/IP 스택(포트 제한 등) 또한 전체 시스템의 병목 구간이 될 수 있음을 학습함.

## 📂 Repository Structure
```text
src
├── server
│   ├── BioStressServer.java    # Thread-per-Request (Blocking) Implementation
│   └── NioStressServer.java    # Asynchronous Channel (Non-blocking) Implementation
└── client
    └── StressClientUI.java     # GUI Load Generator for Stress Testing
```

© 2026 junseowon. All Rights Reserved.
