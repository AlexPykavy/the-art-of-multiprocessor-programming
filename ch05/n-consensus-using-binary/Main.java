import java.util.concurrent.atomic.AtomicInteger;
import java.util.Stack;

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

class StackBinaryConsensus implements Consensus<Boolean> {
    public static final int WIN = 0, LOSE = 1;
    private final String id;
    private final Stack<Integer> stack = new Stack<>();
    private final boolean[] proposed = new boolean[2];

    StackBinaryConsensus(String id) {
        this.id = id;
        this.stack.push(LOSE);
        this.stack.push(WIN);
    }

    public Boolean decide(Boolean value) {
        int me = value ? 1 : 0;
        int another = 1 - me;
        this.proposed[me] = value;

        System.out.printf("Thread %d: proposed value %b in %s\n", ThreadID.get(), value, this.id);

        if (this.stack.pop() == WIN) {
            return this.proposed[me];
        } else {
            return this.proposed[another];
        }
    }

    public boolean isDecided() {
        return this.stack.isEmpty();
    }
}

class CASBinaryConsensus implements Consensus<Boolean> {
    private final AtomicInteger value = new AtomicInteger(-1);

    public Boolean decide(Boolean value) {
        if (this.value.compareAndSet(-1, value ? 1 : 0)) {
            return value;
        }

        return this.value.get() == 1;
    }
}

class NConsensusNode {
    private final StackBinaryConsensus binaryConsensus;
    private final NConsensusNode parent;
    NConsensusNode left, right;
    private boolean winnerDirection;
    private int value;

    NConsensusNode(String id, NConsensusNode parent, int value) {
        this.binaryConsensus = new StackBinaryConsensus(id);
        this.parent = parent;
        this.value = value;
    }

    int decide() {
        NConsensusNode root = this;
        boolean winning = true;
        while (root.parent != null) {
            if (winning) {
                boolean direction = root.parent.right == root;
                root.parent.winnerDirection = root.parent.binaryConsensus.decide(direction);

                winning = direction == root.parent.winnerDirection;
            }

            root = root.parent;
        }

        while (!root.binaryConsensus.isDecided()) {
            // spin wait
        }

        NConsensusNode winner = root;
        while (winner.left != null && winner.right != null) {
            winner = winner.winnerDirection ? winner.right : winner.left;
        }

        return winner.value;
    }
}

class NConsensus implements Consensus<Integer> {
    private final NConsensusNode[] leaves;
    private final int[] proposed;

    NConsensus(int n) {
        this.leaves = new NConsensusNode[n];
        this.proposed = new int[n];
        this.buildTree(null, 0, n - 1);
    }

    private NConsensusNode buildTree(NConsensusNode parent, int from, int to) {
        String id = String.format("Node[%d-%d]", from, to);

        if (from == to) {
            this.leaves[from] = new NConsensusNode(id, parent, from);
            return this.leaves[from];
        }

        int mid = (from + to) / 2;
        NConsensusNode node = new NConsensusNode(id, parent, -1);
        node.left = this.buildTree(node, from, mid);
        node.right = this.buildTree(node, mid + 1, to);

        return node;
    }

    public Integer decide(Integer value) {
        int me = ThreadID.get();
        this.proposed[me] = value;
        int winner = this.leaves[me].decide();

        return this.proposed[winner];
    }
}

public class Main {
    public static void main(String[] args) {
        int n = 5;

        NConsensus consensus = new NConsensus(n);
        Thread[] threads = new Thread[n];
        for (int i = 0; i < n; i++) {
            final int threadNum = i;
            threads[i] = new Thread(() -> {
                System.out.printf("Thread %d has decided value: %d\n", threadNum, consensus.decide(threadNum));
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
