# 汇总双 flavor 单元测试结果。不启动 gradle，只读已生成的 test-results XML；
# 任一 flavor 有 failure/error，或根本没找到结果目录，即以非零退出。
# 用法：先跑 tools/build.sh :app:testOfflineDebugUnitTest :app:testPlusDebugUnitTest，
# 再执行本脚本。

$ErrorActionPreference = 'Stop'
$root = Join-Path $PSScriptRoot '..\..\..\..\app\build\test-results'

function Get-FlavorSummary($dir) {
    if (-not (Test-Path $dir)) {
        Write-Host "MISSING  $dir （测试是否真的跑过？）"
        return @{ tests = -1; bad = 1 }
    }
    $tests = 0; $bad = 0
    Get-ChildItem -Recurse $dir -Filter 'TEST-*.xml' | ForEach-Object {
        $x = [xml](Get-Content $_.FullName -Raw)
        $tests += [int]$x.testsuite.tests
        $bad += [int]$x.testsuite.failures + [int]$x.testsuite.errors
    }
    return @{ tests = $tests; bad = $bad }
}

$totalBad = 0
foreach ($flavor in @('testOfflineDebugUnitTest', 'testPlusDebugUnitTest')) {
    $s = Get-FlavorSummary (Join-Path $root $flavor)
    $tag = $flavor -replace '^test(.+)UnitTest$', '$1'
    if ($s.bad -gt 0) {
        Write-Host ("{0,-8} FAIL  tests={1} failures+errors={2}" -f $tag, $s.tests, $s.bad)
    } else {
        Write-Host ("{0,-8} PASS  tests={1}" -f $tag, $s.tests)
    }
    $totalBad += $s.bad
}

if ($totalBad -ne 0) { exit 1 }
Write-Host '双 flavor 单测全绿'
