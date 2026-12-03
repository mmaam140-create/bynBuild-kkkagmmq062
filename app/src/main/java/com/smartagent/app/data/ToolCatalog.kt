package com.smartagent.app.data

import com.smartagent.app.model.ToolSpec

object ToolCatalog {

    private const val GO_PATH_FIX =
        "(grep -q 'go/bin' ~/.bashrc 2>/dev/null || echo 'export PATH="\$PATH:\$HOME/go/bin:\$HOME/.local/bin:\$HOME/.cargo/bin"' >> ~/.bashrc) && export PATH="\$PATH:\$HOME/go/bin:\$HOME/.local/bin:\$HOME/.cargo/bin""

    private const val PY_PREP =
        "pkg install -y python libyaml clang && pip install --upgrade pip setuptools wheel "PyYAML>=6.0.2""

    fun defaultTools(): MutableList<ToolSpec> = mutableListOf(
        // 1. الوكلاء والهندسة العكسية
        ToolSpec(
            name = "Hermes Agent CLI",
            binary = "hermes",
            category = "الوكلاء والهندسة العكسية",
            description = "وكيل هرمز الذكي مفتوح المصدر (Nous Research)",
            installCommand = "pkg install -y curl git python libyaml clang && pip install --upgrade pip setuptools wheel "PyYAML>=6.0.2" && curl -fsSL https://raw.githubusercontent.com/leecoin06-commits/hermes-agent-android/main/install-android.sh | bash"
        ),
        ToolSpec(
            name = "REA (rea-agents)",
            binary = "rea",
            category = "الوكلاء والهندسة العكسية",
            description = "وكيل الهندسة العكسية المرتبط بـ Ghidra (MCP)",
            installCommand = "pkg install -y nodejs && npm install -g rea-agents",
            dockerFallback = "docker run --rm -it node:22-alpine npx -y rea-agents --help"
        ),
        ToolSpec(
            name = "Ghidra (NSA SRE)",
            binary = "ghidra",
            category = "الوكلاء والهندسة العكسية",
            description = "إطار الهندسة العكسية وفك التجميع (يتطلب JDK 21+)",
            installCommand = "pkg update -y && pkg install -y openjdk-21 curl unzip jq && mkdir -p ~/ghidra && cd ~/ghidra && URL=\$(curl -s https://api.github.com/repos/NationalSecurityAgency/ghidra/releases/latest | jq -r '.assets[] | select(.name | endswith(\".zip\")) | .browser_download_url' | head -n 1) && curl -fL \"\$URL\" -o ghidra.zip && unzip -q -o ghidra.zip && rm -f ghidra.zip && ls -la ~/ghidra",
            dockerFallback = "docker run --rm -it blacktop/ghidra support/analyzeHeadless -help"
        ),
        ToolSpec("OpenJDK 21 (Java)", "javac", "الوكلاء والهندسة العكسية", "بيئة Java لـ Ghidra وGradle", "pkg update -y && pkg install -y openjdk-21"),
        ToolSpec("PyGhidra", "pyghidra", "الوكلاء والهندسة العكسية", "دعم Python 3 داخل Ghidra", "$PY_PREP && pip install pyghidra"),
        ToolSpec("Bun Runtime", "bun", "الوكلاء والهندسة العكسية", "مشغّل سريع لحزم rea-agents", "pkg update -y && pkg install -y curl unzip && curl -fsSL https://bun.sh/install | bash"),
        ToolSpec("Radare2 (r2)", "r2", "الوكلاء والهندسة العكسية", "أداة تحليل وفك تجميع سريعة في Termux", "pkg update -y && pkg install -y radare2"),
        ToolSpec("GDB Debugger", "gdb", "الوكلاء والهندسة العكسية", "منقّح البرامج الثنائية وتتبع التنفيذ", "pkg update -y && pkg install -y gdb"),
        ToolSpec("Binutils (objdump)", "objdump", "الوكلاء والهندسة العكسية", "فحص ملفات ELF والمقاطع الثنائية", "pkg update -y && pkg install -y binutils"),
        ToolSpec("File Utility", "file", "الوكلاء والهندسة العكسية", "التعرف على نوع ومعمارية الملفات", "pkg update -y && pkg install -y file"),

        // 2. بيئات لينكس والحاويات
        ToolSpec("Ubuntu Linux (proot)", "proot-distro", "بيئات لينكس والحاويات", "بيئة Ubuntu معزولة بصلاحيات روت وهمية كاملة", "pkg update -y && pkg install -y proot-distro && proot-distro install ubuntu"),
        ToolSpec(
            name = "reNgine (Docker Recon)",
            binary = "rengine",
            category = "بيئات لينكس والحاويات",
            description = "منصة استطلاع الويب الآلي عبر Docker",
            installCommand = "pkg install -y git make && (test -d ~/rengine || git clone https://github.com/yogeshojha/rengine.git ~/rengine) && cd ~/rengine && ls -la",
            dockerFallback = "(test -d ~/rengine || git clone https://github.com/yogeshojha/rengine.git ~/rengine) && cd ~/rengine && docker compose up -d"
        ),
        ToolSpec("Docker CLI", "docker", "بيئات لينكس والحاويات", "إدارة حاويات Docker (محلياً أو عبر DOCKER_HOST)", "pkg update -y && pkg install -y root-repo && pkg install -y docker || pkg install -y openssh"),
        ToolSpec("Docker Compose", "docker-compose", "بيئات لينكس والحاويات", "تشغيل منظومات الحاويات المتعددة", "$PY_PREP && pip install docker-compose"),
        ToolSpec("Make", "make", "بيئات لينكس والحاويات", "إدارة أوامر البناء والمشاريع", "pkg update -y && pkg install -y make"),
        ToolSpec("OpenSSH", "ssh", "بيئات لينكس والحاويات", "الاتصال الآمن بخادم Linux/Docker بعيد", "pkg update -y && pkg install -y openssh"),
        ToolSpec("tmux", "tmux", "بيئات لينكس والحاويات", "إدارة الجلسات الطرفية المتعددة في الخلفية", "pkg update -y && pkg install -y tmux"),

        // 3. التطوير والشبكة
        ToolSpec("ripgrep (rg)", "rg", "التطوير والشبكة", "بحث فائق السرعة في الأكواد لتقليل استهلاك التوكن", "pkg update -y && pkg install -y ripgrep"),
        ToolSpec("fd-find", "fd", "التطوير والشبكة", "بديل سريع لـ find لاكتشاف ملفات المشاريع", "pkg update -y && pkg install -y fd"),
        ToolSpec("Aider AI", "aider", "الوكلاء والهندسة العكسية", "مساعد برمجة طرفي مع Repo Map وتعديل Diff اقتصادي", "$PY_PREP && pip install aider-chat"),
        ToolSpec("Git", "git", "التطوير والشبكة", "نظام إدارة النسخ والمستودعات", "pkg update -y && pkg install -y git"),
        ToolSpec("Python 3", "python3", "التطوير والشبكة", "بايثون + libyaml لإصلاح حزم Python 3.14", PY_PREP, "docker run --rm -it python:3.12-slim python3"),
        ToolSpec("Node.js", "node", "التطوير والشبكة", "بيئة تشغيل جافاسكربت و npm", "pkg update -y && pkg install -y nodejs", "docker run --rm -it node:22-alpine node"),
        ToolSpec("Go (Golang)", "go", "التطوير والشبكة", "لغة Go + ضبط PATH تلقائياً", "pkg update -y && pkg install -y golang && $GO_PATH_FIX", "docker run --rm -it golang:1.23-alpine go version"),
        ToolSpec("jq", "jq", "التطوير والشبكة", "معالج JSON من سطر الأوامر", "pkg update -y && pkg install -y jq"),
        ToolSpec("GitHub CLI", "gh", "التطوير والشبكة", "إدارة مستودعات GitHub من الطرفية", "pkg update -y && pkg install -y gh"),
        ToolSpec("cURL", "curl", "التطوير والشبكة", "إرسال طلبات HTTP واختبار API", "pkg update -y && pkg install -y curl"),
        ToolSpec("Wget", "wget", "التطوير والشبكة", "تنزيل الملفات من سطر الأوامر", "pkg update -y && pkg install -y wget"),
        ToolSpec("Nmap", "nmap", "التطوير والشبكة", "فحص المنافذ والشبكات", "pkg update -y && pkg install -y nmap", "docker run --rm instrumentisto/nmap --version"),
        ToolSpec("Hydra", "hydra", "التطوير والشبكة", "أداة اختبار قوة كلمات المرور والخدمات", "pkg update -y && pkg install -y hydra || proot-distro login ubuntu -- apt-get install -y hydra"),

        // 4. الاستطلاع وأمن الويب (ProjectDiscovery + Bug Bounty Toolkit)
        ToolSpec("Subfinder", "subfinder", "أمن الويب والاستطلاع", "اكتشاف النطاقات الفرعية بسرعة عالية", "pkg install -y golang && go install -v github.com/projectdiscovery/subfinder/v2/cmd/subfinder@latest && $GO_PATH_FIX"),
        ToolSpec("httpx", "httpx", "أمن الويب والاستطلاع", "فحص النطاقات وخوادم HTTP الحية", "pkg install -y golang && go install -v github.com/projectdiscovery/httpx/cmd/httpx@latest && $GO_PATH_FIX", "docker run --rm projectdiscovery/httpx:latest -version"),
        ToolSpec("Nuclei", "nuclei", "أمن الويب والاستطلاع", "ماسح الثغرات المعتمد على القوالب", "pkg install -y golang && go install -v github.com/projectdiscovery/nuclei/v3/cmd/nuclei@latest && $GO_PATH_FIX", "docker run --rm projectdiscovery/nuclei:latest -version"),
        ToolSpec("Katana", "katana", "أمن الويب والاستطلاع", "زاحف روابط وتطبيقات الويب", "pkg install -y golang && go install -v github.com/projectdiscovery/katana/cmd/katana@latest && $GO_PATH_FIX", "docker run --rm projectdiscovery/katana:latest -version"),
        ToolSpec("Naabu", "naabu", "أمن الويب والاستطلاع", "ماسح منافذ سريع من ProjectDiscovery", "pkg install -y golang libpcap && go install -v github.com/projectdiscovery/naabu/v2/cmd/naabu@latest && $GO_PATH_FIX"),
        ToolSpec("dnsx", "dnsx", "أمن الويب والاستطلاع", "فحص واستعلام سجلات DNS المتعدد", "pkg install -y golang && go install -v github.com/projectdiscovery/dnsx/cmd/dnsx@latest && $GO_PATH_FIX"),
        ToolSpec("asnmap", "asnmap", "أمن الويب والاستطلاع", "تحديد نطاقات IP وASN للشبكات", "pkg install -y golang && go install -v github.com/projectdiscovery/asnmap/cmd/asnmap@latest && $GO_PATH_FIX"),
        ToolSpec("Waybackurls", "waybackurls", "أمن الويب والاستطلاع", "استخراج الروابط المؤرشفة من Wayback Machine", "pkg install -y golang && go install -v github.com/tomnomnom/waybackurls@latest && $GO_PATH_FIX"),
        ToolSpec("Amass", "amass", "أمن الويب والاستطلاع", "تخطيط سطح الهجوم واكتشاف النطاقات (OWASP)", "pkg install -y golang && go install -v github.com/owasp-amass/amass/v4/...@master && $GO_PATH_FIX"),
        ToolSpec("ffuf", "ffuf", "أمن الويب والاستطلاع", "اكتشاف المسارات والمعاملات السريع (Go)", "pkg install -y golang && go install -v github.com/ffuf/ffuf/v2@latest && $GO_PATH_FIX"),
        ToolSpec("Gobuster", "gobuster", "أمن الويب والاستطلاع", "تخمين المسارات والنطاقات الفرعية (Go)", "pkg install -y golang && go install -v github.com/OJ/gobuster/v3@latest && $GO_PATH_FIX"),
        ToolSpec("Dalfox", "dalfox", "أمن الويب والاستطلاع", "فحص ثغرات XSS وتحليل المعاملات", "pkg install -y golang && go install -v github.com/hahwul/dalfox/v2@latest && $GO_PATH_FIX"),
        ToolSpec("WAFW00F", "wafw00f", "أمن الويب والاستطلاع", "كشف نوع جدار الحماية (WAF)", "$PY_PREP && pip install wafw00f"),
        ToolSpec("Wapiti", "wapiti", "أمن الويب والاستطلاع", "ماسح ثغرات تطبيقات الويب", "$PY_PREP && pip install wapiti3"),
        ToolSpec("SQLMap", "sqlmap", "أمن الويب والاستطلاع", "اختبار حقن قواعد البيانات SQLi", "$PY_PREP && pkg install -y git && pip install sqlmap"),
        ToolSpec("Dirsearch", "dirsearch", "أمن الويب والاستطلاع", "اكتشاف المجلدات والملفات المخفية بالويب", "$PY_PREP && pip install dirsearch"),
        ToolSpec(
            name = "Commix",
            binary = "commix",
            category = "أمن الويب والاستطلاع",
            description = "أداة فحص حقن أوامر النظام (Command Injection)",
            installCommand = "pkg install -y python git && (test -d ~/commix || git clone https://github.com/commixproject/commix.git ~/commix) && chmod +x ~/commix/commix.py && ln -sf ~/commix/commix.py \"\$PREFIX/bin/commix\""
        ),
        ToolSpec(
            name = "Nikto",
            binary = "nikto",
            category = "أمن الويب والاستطلاع",
            description = "فحص خوادم الويب والإعدادات الخاطئة",
            installCommand = "pkg install -y perl git && (test -d ~/nikto || git clone https://github.com/sullo/nikto.git ~/nikto) && chmod +x ~/nikto/program/nikto.pl && ln -sf ~/nikto/program/nikto.pl \"\$PREFIX/bin/nikto\"",
            dockerFallback = "docker run --rm sullo/nikto -Version"
        ),
        ToolSpec(
            name = "Feroxbuster",
            binary = "feroxbuster",
            category = "أمن الويب والاستطلاع",
            description = "اكتشاف المحتوى المتكرر بلغة Rust",
            installCommand = "pkg install -y rust && cargo install feroxbuster && $GO_PATH_FIX",
            dockerFallback = "docker run --rm epi052/feroxbuster:latest --version"
        )
    )

    fun diagnoseCommandError(output: String): Pair<String, String>? {
        return when {
            output.contains("cython_sources") || output.contains("Failed to build 'PyYAML'") ->
                "إصلاح خطأ PyYAML لبايثون 3.14" to "$PY_PREP"
            output.contains("Unable to locate package ffuf") || output.contains("Unable to locate package gobuster") ->
                "تثبيت أدوات Go (ffuf + gobuster) بالطريقة الصحيحة" to "pkg install -y golang && go install -v github.com/ffuf/ffuf/v2@latest && go install -v github.com/OJ/gobuster/v3@latest && $GO_PATH_FIX"
            output.contains("termux-root") || output.contains("mirrors.utermux.dev") ->
                "إصلاح مستودعات Termux المعطلة" to "rm -f "\$PREFIX/etc/apt/sources.list.d/root.list" && echo 'deb https://grimler.se/termux/termux-main stable main' > "\$PREFIX/etc/apt/sources.list" && apt update -y"
            output.contains("command not found") && output.contains("go") ->
                "إضافة مسار Go وCargo إلى PATH" to GO_PATH_FIX
            else -> null
        }
    }

    fun withDockerEnv(command: String, dockerHost: String): String {
        val cleanHost = dockerHost.trim().replace("'", "")
        return if (cleanHost.isNotBlank()) {
            "export DOCKER_HOST='$cleanHost' && $command"
        } else {
            command
        }
    }

    fun buildDockerHealthScript(dockerHost: String): String {
        val core = listOf(
            "if command -v docker >/dev/null 2>&1; then",
            "  echo 'DOCKER_CLI:INSTALLED'",
            "  docker --version",
            "  docker info --format 'Server: {{.ServerVersion}} | Containers: {{.ContainersRunning}}/{{.Containers}} | Images: {{.Images}}' 2>&1 || echo 'DOCKER_DAEMON:UNREACHABLE'",
            "  docker ps --format 'table {{.Names}}\t{{.Image}}\t{{.Status}}' 2>/dev/null | head -n 15",
            "else",
            "  echo 'DOCKER_CLI:MISSING'",
            "fi"
        ).joinToString("\n")
        return withDockerEnv(core, dockerHost)
    }

    fun buildAuditScript(binaries: List<String>, dockerHost: String = ""): String {
        val safeBins = binaries
            .map { it.replace(Regex("[^a-zA-Z0-9._-]"), "") }
            .filter { it.isNotBlank() }
            .distinct()
        val listStr = safeBins.joinToString(" ")
        val core = listOf(
            "export PATH=\"\$PATH:\$HOME/go/bin:\$HOME/.local/bin:\$HOME/.cargo/bin:\$HOME/.bun/bin\"",
            "for bin in $listStr; do",
            "  if [ \"\$bin\" = \"rengine\" ]; then",
            "    if [ -d \"\$HOME/rengine\" ] || (command -v docker >/dev/null 2>&1 && docker ps -a --format '{{.Names}}' 2>/dev/null | grep -qi rengine); then",
            "      echo \"INSTALLED:rengine\"",
            "    else",
            "      echo \"MISSING:rengine\"",
            "    fi",
            "  elif [ \"\$bin\" = \"ghidra\" ]; then",
            "    if command -v ghidraRun >/dev/null 2>&1 || [ -n \"\$GHIDRA_INSTALL_DIR\" ] || ls -d \$HOME/ghidra/ghidra_* >/dev/null 2>&1; then",
            "      echo \"INSTALLED:ghidra\"",
            "    else",
            "      echo \"MISSING:ghidra\"",
            "    fi",
            "  elif [ \"\$bin\" = \"rea\" ]; then",
            "    if command -v rea-agents >/dev/null 2>&1 || command -v rea >/dev/null 2>&1; then",
            "      echo \"INSTALLED:rea\"",
            "    else",
            "      echo \"MISSING:rea\"",
            "    fi",
            "  elif [ \"\$bin\" = \"pyghidra\" ]; then",
            "    if command -v python3 >/dev/null 2>&1 && python3 -c 'import pyghidra' >/dev/null 2>&1; then",
            "      echo \"INSTALLED:pyghidra\"",
            "    else",
            "      echo \"MISSING:pyghidra\"",
            "    fi",
            "  elif [ \"\$bin\" = \"docker-compose\" ]; then",
            "    if command -v docker-compose >/dev/null 2>&1 || (command -v docker >/dev/null 2>&1 && docker compose version >/dev/null 2>&1); then",
            "      echo \"INSTALLED:docker-compose\"",
            "    else",
            "      echo \"MISSING:docker-compose\"",
            "    fi",
            "  elif command -v \"\$bin\" >/dev/null 2>&1; then",
            "    echo \"INSTALLED:\$bin\"",
            "  else",
            "    echo \"MISSING:\$bin\"",
            "  fi",
            "done"
        ).joinToString("\n")
        return withDockerEnv(core, dockerHost)
    }
}
