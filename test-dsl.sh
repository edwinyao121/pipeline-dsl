#!/bin/bash

# JSON DSL 测试脚本
# 使用方法: ./test-dsl.sh [json文件路径]

PROJECT_DIR="/home/edwin/桌面/claude-project/jenkins-extension/pipeline-dsl"
EXAMPLE_DIR="$PROJECT_DIR/docs/test/example"
REPORT_FILE="$PROJECT_DIR/docs/test/TEST_REPORT.md"

# 获取所有示例 JSON 文件
if [ -n "$1" ]; then
    FILES=("$1")
else
    FILES=("$EXAMPLE_DIR"/*.json)
fi

# 统计
TOTAL=0
PASS=0
FAIL=0

echo "# JSON DSL 测试报告" > "$REPORT_FILE"
echo "" >> "$REPORT_FILE"
echo "生成时间: $(date '+%Y-%m-%d %H:%M:%S')" >> "$REPORT_FILE"
echo "" >> "$REPORT_FILE"
echo "## 测试说明" >> "$REPORT_FILE"
echo "" >> "$REPORT_FILE"
echo "- Parser 测试: 验证 JSON 能否被正确解析为内部模型" >> "$REPORT_FILE"
echo "- Validator 测试: 验证 DSL 是否符合 1.0 规范" >> "$REPORT_FILE"
echo "" >> "$REPORT_FILE"
echo "---\n" >> "$REPORT_FILE"
echo "## 测试结果汇总\n" >> "$REPORT_FILE"
echo "| 文件 | Parser | Validator |" >> "$REPORT_FILE"
echo "|:-----|:------:|:---------:|" >> "$REPORT_FILE"

for file in "${FILES[@]}"; do
    if [ ! -f "$file" ]; then
        continue
    fi

    TOTAL=$((TOTAL + 1))
    filename=$(basename "$file")

    # 检查是否有对应的 Jenkinsfile 用于对比
    jenkinsfile="${file%.json}.Jenkinsfile"
    has_jenkinsfile="❌"
    if [ -f "$jenkinsfile" ]; then
        has_jenkinsfile="✅"
    fi

    # 运行 Java 测试
    result=$(java -cp "$PROJECT_DIR/target/classes:$PROJECT_DIR/target/test-classes:$(find ~/.m2 -name '*.jar' 2>/dev/null | tr '\n' ':')" \
        com.jerkins.dsl.TestRunner "$file" 2>&1)

    parser_status="✅"
    validator_status="✅"

    if echo "$result" | grep -q "Parser:FAIL"; then
        parser_status="❌"
    fi
    if echo "$result" | grep -q "Validator:FAIL"; then
        validator_status="❌"
    fi

    if [ "$parser_status" = "✅" ] && [ "$validator_status" = "✅" ]; then
        PASS=$((PASS + 1))
    else
        FAIL=$((FAIL + 1))
    fi

    echo "| $filename | $parser_status | $validator_status |" >> "$REPORT_FILE"
done

echo "" >> "$REPORT_FILE"
echo "总计: $TOTAL | 通过: $PASS | 失败: $FAIL" >> "$REPORT_FILE"
echo "" >> "$REPORT_FILE"

if [ $FAIL -gt 0 ]; then
    echo "---\n" >> "$REPORT_FILE"
    echo "## 失败详情\n" >> "$REPORT_FILE"
    echo "| 文件 | 错误类型 | 错误信息 |" >> "$REPORT_FILE"
    echo "|:-----|:---------|:---------|" >> "$REPORT_FILE"

    for file in "${FILES[@]}"; do
        if [ ! -f "$file" ]; then
            continue
        fi

        filename=$(basename "$file")
        result=$(java -cp "$PROJECT_DIR/target/classes:$PROJECT_DIR/target/test-classes:$(find ~/.m2 -name '*.jar' 2>/dev/null | tr '\n' ':')" \
            com.jerkins.dsl.TestRunner "$file" 2>&1)

        if echo "$result" | grep -q "FAIL"; then
            error_msg=$(echo "$result" | grep "FAIL" | head -1 | cut -d':' -f3-)
            echo "| $filename | FAIL | ${error_msg:-未知错误} |" >> "$REPORT_FILE"
        fi
    done
fi

echo "报告已生成: $REPORT_FILE"
cat "$REPORT_FILE"
