class SafeBinaryMRegister {
  public static final int LOG_M = 64;

  private final boolean[] bits = new boolean[LOG_M];

  public void write(int value) {
    for (int i = 0; i < LOG_M; i++) {
      bits[i] = (value & (1 << i)) != 0;
    }
  }

  public int read() {
    int value = 0;
    for (int i = 0; i < LOG_M; i++) {
      if (bits[i]) {
        value |= (1 << i);
      }
    }
    return value;
  }
}

class OneRegularMRegister {
  private SafeBinaryMRegister[] registers = new SafeBinaryMRegister[2];
  private volatile boolean lastWrittenIndex = false;

  public OneRegularMRegister() {
    registers[0] = new SafeBinaryMRegister();
    registers[1] = new SafeBinaryMRegister();
  }

  public void write(int value) {
    if (lastWrittenIndex) {
      registers[0].write(value);
      lastWrittenIndex = false;
    } else {
      registers[1].write(value);
      lastWrittenIndex = true;
    }
  }

  public int read() {
    if (lastWrittenIndex) {
      return registers[1].read();
    }

    return registers[0].read();
  }
}
