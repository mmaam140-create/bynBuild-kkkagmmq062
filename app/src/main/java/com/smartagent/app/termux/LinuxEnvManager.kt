package com.smartagent.app.termux

/**
 * Full automated provisioner for an isolated Ubuntu Linux environment inside Termux (proot-distro).
 * Downloads & installs Ubuntu, sets up simulated root (uid 0), DNS, C/Python/Go toolchains,
 * NousResearch Hermes Agent inside /opt/hermes-venv, and the complete Bug Bounty / RE toolkit.
 */
object LinuxEnvManager {

    fun buildAutoSetupUbuntuCommand(): String = listOf(
        "set -e",
        "rm -f "\$PREFIX/etc/apt/sources.list.d/root.list" 2>/dev/null || true",
        "pkg update -y && pkg install -y proot-distro curl git",
        "(proot-distro list 2>/dev/null | grep -qi 'ubuntu.*installed') || proot-distro install ubuntu",
        "proot-distro login ubuntu -- bash -lc '" +
            "export DEBIAN_FRONTEND=noninteractive; " +
            "echo "nameserver 1.1.1.1" > /etc/resolv.conf; echo "nameserver 8.8.8.8" >> /etc/resolv.conf; " +
            "apt-get update -y && apt-get install -y --no-install-recommends " +
            "build-essential curl wget git jq unzip ca-certificates tmux openssh-client " +
            "python3 python3-pip python3-venv libyaml-dev golang nmap sqlmap nikto hydra dnsutils net-tools radare2 gdb file; " +
            "mkdir -p /root/.hermes/skills /root/go/bin; " +
            "grep -q "/root/go/bin" /root/.bashrc || echo "export PATH=\$PATH:/root/go/bin:/opt/hermes-venv/bin:/root/.local/bin" >> /root/.bashrc; " +
            "export PATH=\$PATH:/root/go/bin:/opt/hermes-venv/bin; " +
            "python3 -m venv /opt/hermes-venv && /opt/hermes-venv/bin/pip install --upgrade pip setuptools wheel "PyYAML>=6.0.2" && " +
            "(/opt/hermes-venv/bin/pip install hermes-agent || echo "[i] تم تجهيز venv لهرمز"); " +
            "go install -v github.com/projectdiscovery/subfinder/v2/cmd/subfinder@latest || true; " +
            "go install -v github.com/projectdiscovery/httpx/cmd/httpx@latest || true; " +
            "go install -v github.com/projectdiscovery/nuclei/v3/cmd/nuclei@latest || true; " +
            "go install -v github.com/ffuf/ffuf/v2@latest || true; " +
            "go install -v github.com/OJ/gobuster/v3@latest || true; " +
            "echo "=== HERMES_UBUNTU_ISOLATED_READY uid=\$(id -u) ==="'"
    ).joinToString(" && ")

    fun buildInstallUbuntuCommand(): String = buildAutoSetupUbuntuCommand()

    fun buildCheckLinuxCommand(): String = listOf(
        "if command -v proot-distro >/dev/null 2>&1; then",
        "  echo 'PROOT_DISTRO:INSTALLED'",
        "  proot-distro login ubuntu -- bash -lc 'export PATH=\$PATH:/root/go/bin:/opt/hermes-venv/bin; echo LINUX_UID=\$(id -u); cat /etc/os-release | head -n 2; which python3 go nmap sqlmap hydra subfinder httpx nuclei ffuf gobuster hermes 2>/dev/null' 2>&1 || echo 'UBUNTU:NOT_INSTALLED'",
        "else",
        "  echo 'PROOT_DISTRO:MISSING'",
        "fi"
    ).joinToString("\n")

    fun wrapForProotUbuntu(command: String, fixLowPorts: Boolean = true): String {
        val envInit = "export PATH=\$PATH:/root/go/bin:/opt/hermes-venv/bin:/root/.local/bin:/usr/local/go/bin; "
        val escaped = (envInit + command).replace("'", "'\"'\"'")
        val portFlag = if (fixLowPorts) "--fix-low-ports " else ""
        return "proot-distro login ${portFlag}ubuntu -- bash -lc '$escaped'"
    }
}
