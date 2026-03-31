#!/bin/bash
echo "=========================================="
echo " Energy-Aware SMTP — Experiment Runner"
echo " Compiling Java source files..."
echo "=========================================="

mkdir -p out results

# Compile all files
javac -d out -sourcepath src \
  src/smtp/common/EnergyMode.java \
  src/smtp/common/EmailMessage.java \
  src/smtp/common/DeviceState.java \
  src/smtp/common/TokenUtil.java \
  src/smtp/server/ModeSelector.java \
  src/smtp/server/SessionStore.java \
  src/smtp/server/AdaptiveDelivery.java \
  src/smtp/server/SMTPServer.java \
  src/smtp/client/SMTPClient.java \
  src/smtp/Main.java \
  src/smtp/ExperimentRunner.java

if [ $? -ne 0 ]; then
  echo "BUILD FAILED"
  exit 1
fi

echo "Build successful."
echo ""
echo "Choose what to run:"
echo "  1) GUI Demo (for patent examiner)"
echo "  2) Experiment Runner (for research results)"
echo ""
read -p "Enter 1 or 2: " choice

if [ "$choice" = "1" ]; then
  java -cp out smtp.Main
else
  java -cp out smtp.ExperimentRunner 2>&1 | tee results/console_output.txt
  echo ""
  echo "Results saved in results/ folder"
fi