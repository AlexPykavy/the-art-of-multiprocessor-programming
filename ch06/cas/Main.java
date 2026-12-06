import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.LinkedList;
import java.util.Objects;
import java.util.Stack;
import java.util.Queue;

class ThreadID {
    private static final AtomicInteger nextId = new AtomicInteger(0);
    private static final ThreadLocal<Integer> threadId = 
        ThreadLocal.withInitial(() -> nextId.getAndIncrement());

    public static int get() {
        return threadId.get();
    }
}

interface Consensus<T> {
    T decide(T value);
}

class StackBinaryConsensus<T> implements Consensus<T> {
    public static final int WIN = 0, LOSE = 1;
    private final Stack<Integer> stack = new Stack<>();
    private final AtomicReferenceArray<T> proposed = new AtomicReferenceArray<>(2);

    StackBinaryConsensus() {
        this.stack.push(LOSE);
        this.stack.push(WIN);
    }

    public T decide(T value) {
        int me = ThreadID.get();
        int another = 1 - me;
        this.proposed.set(me, value);

        if (this.stack.pop() == WIN) {
            return this.proposed.get(me);
        } else {
            return this.proposed.get(another);
        }
    }
}

abstract class Node<T> {
    private final Consensus<Node<T>> consensus;
    private volatile Node<T> next;
    protected volatile T state;
    volatile int seq;

    Node() {
        this.consensus = new StackBinaryConsensus<>();
    }

    public Node<T> decideNext(Node<T> proposed) {
        this.next = this.consensus.decide(proposed);
        return this.next;
    }

    public abstract void apply(Node<T> prev);
    
    public static <T> Node<T> max(AtomicReferenceArray<Node<T>> nodes) {
        Node<T> maxNode = nodes.get(0);
        for (int i = 1; i < nodes.length(); i++) {
            if (nodes.get(i) != null && nodes.get(i).seq > maxNode.seq) {
                maxNode = nodes.get(i);
            }
        }

        return maxNode;
    }
}

class GetOp<T> extends Node<T> {
    public void apply(Node<T> prev) {
        this.state = prev.state;
    }

    public T result() {
        return this.state;
    }
}

class CASOp<T> extends Node<T> {
    private final T expectedValue, newValue;
    private volatile boolean result;

    CASOp(T expectedValue, T newValue) {
        this.expectedValue = expectedValue;
        this.newValue = newValue;
    }

    public void apply(Node<T> prev) {
        if (Objects.equals(this.expectedValue, prev.state)) {
            this.state = newValue;
            this.result = true;
        } else {
            this.state = prev.state;
        }
    }

    public boolean result() {
        return this.result;
    }
}

class CASRegister<T> {
    private final AtomicReferenceArray<Node<T>> announce;
    private final AtomicReferenceArray<Node<T>> head;
    private final Node<T> tail = new GetOp<>();

    CASRegister(int n) {
        this.tail.seq = 1;
        this.announce = new AtomicReferenceArray<>(n);
        this.head = new AtomicReferenceArray<>(n);
        for (int i = 0; i < n; i++) {
            this.announce.set(i, this.tail);
            this.head.set(i, this.tail);
        }
    }

    public T get() {
        GetOp<T> op = new GetOp<>();
        log(op);
        return op.result();
    }

    public boolean compareAndSet(T expectedValue, T newValue) {
        CASOp<T> op = new CASOp<>(expectedValue, newValue);
        log(op);
        return op.result();
    }

    private void log(Node<T> node) {
        int me = ThreadID.get();

        this.announce.set(me, node);
        while (node.seq == 0) {
            Node<T> before = Node.max(this.head);
            Node<T> prefer = this.announce.get((before.seq + 1) % this.announce.length());
            if (prefer.seq != 0) {
                prefer = node;
            }

            Node<T> after = before.decideNext(prefer);
            after.apply(before);
            after.seq = before.seq + 1;
            this.head.set(me, after);
        }
    }
}

public class Main {
    public static void main(String[] args) {
        int n = 5;

        CASRegister<Integer> casRegister = new CASRegister<>(n);
        Thread[] threads = new Thread[n];
        for (int i = 0; i < n; i++) {
            final int threadNum = i;
            threads[i] = new Thread(() -> {
                for (int j = 0; j < 10; j++) {
                    Integer value = casRegister.get();
                    Integer newValue = value == null ? 0 : value + 1;

                    System.out.printf("Thread[%d]: get() = %d\n", threadNum, value);

                    boolean ok = casRegister.compareAndSet(value, newValue);
                    System.out.printf("Thread[%d]: compareAndSet(%d, %d) = %b\n", threadNum, value, newValue, ok);
                }
            });
            threads[i].start();
        }

        for (int i = 0; i < n; i++) {
            try {
                threads[i].join();
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
        }
    }
}