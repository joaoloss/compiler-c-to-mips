package mips;

// Labels ativos para break e continue do while corrente.
class MipsLoopContext {
    final String continueLabel;
    final String breakLabel;

    MipsLoopContext(String continueLabel, String breakLabel) {
        this.continueLabel = continueLabel;
        this.breakLabel = breakLabel;
    }
}
