import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.LinkedList;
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

class Node<T> {
    private final Consensus<Node<T>> consensus;
    volatile T expectedValue, value;
    volatile int seq;
    volatile Node<T> next;

    Node(T expectedValue, T value) {
        this.expectedValue = expectedValue;
        this.value = value;
        this.consensus = new StackBinaryConsensus<>();
    }

    public Node<T> decideNext(Node<T> proposed) {
        return this.consensus.decide(proposed);
    }
    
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

class CASRegister<T> {
    private final AtomicReferenceArray<Node<T>> announce;
    private final AtomicReferenceArray<Node<T>> head;
    private final Node<T> tail = new Node<>(null, null);

    CASRegister(int n) {
        this.tail.seq = 1;
        this.announce = new AtomicReferenceArray<>(n);
        this.head = new AtomicReferenceArray<>(n);
        for (int i = 0; i < n; i++) {
            this.head.set(i, this.tail);
        }
    }

    public T get() {
        return Node.max(this.head).value;
    }

    public boolean compareAndSet(T expectedValue, T newValue) {
        int me = ThreadID.get();
        Node<T> node = new Node<>(expectedValue, newValue);

        this.announce.set(me, node);
        while (node.seq == 0) {
            Node<T> before = this.head.get(me); // maybe Node.max(this.head) is better
            if (before.value != expectedValue) {
                this.announce.set(me, null);
                return false;
            }

            Node<T> prefer = this.announce.get((before.seq + 1) % this.announce.length());
            if (prefer == null || prefer.seq != 0) {
                prefer = node;
            }

            Node<T> after = before.decideNext(prefer);
            before.next = after;
            if (after.expectedValue != before.value) {
                after.value = before.value;
            }
            after.seq = before.seq + 1;
            this.head.set(me, after);
        }

        return node.value == newValue;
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
                for (int j = 0; j < 100; j++) {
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