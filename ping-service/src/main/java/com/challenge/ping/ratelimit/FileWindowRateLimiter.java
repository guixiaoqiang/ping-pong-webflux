package com.challenge.ping.ratelimit;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.util.Optional;

/**
 * 基于共享状态文件和 {@link FileLock} 的跨 JVM 固定秒窗口限流器。
 * <p>
 * 所有 Ping 进程访问同一个状态文件。每次申请许可时先取得排他文件锁，
 * 再原子性地读取、判断并写回当前秒的计数，从而保证所有进程合计不超过配置上限。
 */
public final class FileWindowRateLimiter implements RequestRateLimiter {

    /** 状态文件允许的最大字节数，超出时视为无效状态并在本次请求中重置。 */
    private static final int MAX_STATE_BYTES = 128;

    /** 跨进程共享的限流状态文件。 */
    private final Path stateFile;

    /** 提供当前秒窗口的时间来源。 */
    private final Clock clock;

    /** 单个秒窗口内允许发出的最大请求数。 */
    private final int limit;

    /**
     * 创建文件窗口限流器。
     *
     * @param stateFile 多个 Ping JVM 共享的状态文件路径
     * @param clock 当前时间来源
     * @param limit 每秒允许的最大请求数，必须大于零
     */
    public FileWindowRateLimiter(Path stateFile, Clock clock, int limit) {
        if (limit < 1) {
            throw new IllegalArgumentException("limit must be at least one");
        }
        this.stateFile = stateFile.toAbsolutePath();
        this.clock = clock;
        this.limit = limit;
    }

    /**
     * 在文件锁保护下申请当前秒的一个发送许可。
     * <p>
     * 文件状态格式为 {@code epochSecond,count}。文件损坏或属于上一秒时，
     * 会将本次申请视为新秒窗口的第一次申请。
     *
     * @return 允许发送或被本地限流的结果
     */
    @Override
    public PermitDecision tryAcquire() {
        createParentDirectory();
        try (FileChannel channel = FileChannel.open(stateFile,
                StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE);
             FileLock ignored = channel.lock()) {
            long currentSecond = clock.instant().getEpochSecond();
            WindowState currentState = readState(channel)
                    .filter(state -> state.second() == currentSecond)
                    .orElse(new WindowState(currentSecond, 0));

            if (currentState.count() >= limit) {
                return PermitDecision.RATE_LIMITED;
            }

            writeState(channel, new WindowState(currentSecond, currentState.count() + 1));
            return PermitDecision.ALLOWED;
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot update rate-limit state " + stateFile, exception);
        }
    }

    /**
     * 确保状态文件的父目录存在。
     */
    private void createParentDirectory() {
        Path parent = stateFile.getParent();
        if (parent == null) {
            return;
        }
        try {
            Files.createDirectories(parent);
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot create rate-limit directory " + parent, exception);
        }
    }

    /**
     * 从已锁定的文件通道读取并解析限流状态。
     *
     * @param channel 已取得排他锁的状态文件通道
     * @return 格式正确且计数非负的状态；空文件、过大文件或无效内容返回空结果
     * @throws IOException 读取文件失败时抛出
     */
    private Optional<WindowState> readState(FileChannel channel) throws IOException {
        long stateSize = channel.size();
        if (stateSize == 0 || stateSize > MAX_STATE_BYTES) {
            return Optional.empty();
        }

        ByteBuffer buffer = ByteBuffer.allocate((int) stateSize);
        channel.position(0);
        while (buffer.hasRemaining() && channel.read(buffer) != -1) {
            // 循环读取，直到已消费完这段很小的持久化状态。
        }

        String[] fields = StandardCharsets.UTF_8.decode((ByteBuffer) buffer.flip())
                .toString()
                .trim()
                .split(",", -1);
        if (fields.length != 2) {
            return Optional.empty();
        }

        try {
            long second = Long.parseLong(fields[0]);
            int count = Integer.parseInt(fields[1]);
            return count < 0 ? Optional.empty() : Optional.of(new WindowState(second, count));
        } catch (NumberFormatException ignored) {
            return Optional.empty();
        }
    }

    /**
     * 将最新秒窗口状态写入已锁定的文件，并强制刷新至存储介质。
     *
     * @param channel 已取得排他锁的状态文件通道
     * @param state 即将持久化的秒窗口状态
     * @throws IOException 写入文件失败时抛出
     */
    private void writeState(FileChannel channel, WindowState state) throws IOException {
        ByteBuffer buffer = StandardCharsets.UTF_8.encode(state.second() + "," + state.count() + System.lineSeparator());
        channel.truncate(0);
        channel.position(0);
        while (buffer.hasRemaining()) {
            channel.write(buffer);
        }
        channel.force(true);
    }

    /**
     * 状态文件中保存的秒窗口和该窗口内已发放的许可数量。
     *
     * @param second UTC Unix 时间戳秒
     * @param count 当前秒内已经发放的许可数量
     */
    private record WindowState(long second, int count) {
    }
}
