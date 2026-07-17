$ErrorActionPreference = "Stop"
$outFile = "c:\finrag-dev\tmp-eval-results.json"
$base = "http://localhost:8081/api/rag/ask"

$cases = @(
  @{ id=1;  category="Données chiffrées"; difficulty="Facile"; behavior="answer_with_source"; q="Quel est le total de l'actif de LUCULLUS au 31/12/2025 ?"; expected="10 109 969 €" },
  @{ id=2;  category="Données chiffrées"; difficulty="Facile"; behavior="answer_with_source"; q="Quel est le résultat net de l'exercice 2025 ?"; expected="713 591 €" },
  @{ id=3;  category="Données chiffrées"; difficulty="Facile"; behavior="answer_with_source"; q="Quel est le montant net du chiffre d'affaires 2025 ?"; expected="11 906 464 €" },
  @{ id=4;  category="Données chiffrées"; difficulty="Facile"; behavior="answer_with_source"; q="Quel est le total des dettes financières au 31/12/2025 ?"; expected="2 169 646 €" },
  @{ id=5;  category="Données chiffrées"; difficulty="Facile"; behavior="answer_with_source"; q="Quel est le total des capitaux propres au 31/12/2025 ?"; expected="6 028 971 €" },
  @{ id=6;  category="Données chiffrées"; difficulty="Facile"; behavior="answer_with_source"; q="Quel est le montant des disponibilités (trésorerie) au 31/12/2025 ?"; expected="1 909 011 €" },
  @{ id=7;  category="Données chiffrées"; difficulty="Facile"; behavior="answer_with_source"; q="Quel est le résultat d'exploitation de l'exercice 2025 ?"; expected="987 371 €" },
  @{ id=8;  category="Données chiffrées"; difficulty="Facile"; behavior="answer_with_source"; q="Quel est le montant des salaires et traitements en 2025 ?"; expected="1 407 443 €" },
  @{ id=9;  category="Analyse financière"; difficulty="Moyen"; behavior="answer_with_source"; q="Quel est le taux de marge d'exploitation de LUCULLUS en 2025 ?"; expected="8,3% (987 371 / 11 906 464)" },
  @{ id=10; category="Analyse financière"; difficulty="Moyen"; behavior="answer_with_source"; q="L'entreprise est-elle plus endettée en 2025 qu'en 2024 ?"; expected="Oui — dettes 4 075 015 (2025) vs 3 266 447 (2024)" },
  @{ id=11; category="Analyse financière"; difficulty="Moyen"; behavior="answer_with_source"; q="Le résultat net a-t-il progressé par rapport à 2024 ?"; expected="+16% : 713 591 (2025) vs 615 336 (2024)" },
  @{ id=12; category="Analyse financière"; difficulty="Moyen"; behavior="answer_with_source"; q="Quel est le ratio dettes financières / capitaux propres ?"; expected="0,36x (2 169 646 / 6 028 971) — faible endettement" },
  @{ id=13; category="Analyse financière"; difficulty="Difficile"; behavior="answer_with_source"; q="La trésorerie disponible couvre-t-elle les dettes à court terme ?"; expected="Non — tréso 1 909 011 < dettes CT 2 507 461" },
  @{ id=14; category="Analyse financière"; difficulty="Moyen"; behavior="answer_with_source"; q="Quelle est l'évolution du chiffre d'affaires entre 2024 et 2025 ?"; expected="+22,5% (9 719 023 → 11 906 464)" },
  @{ id=15; category="Analyse financière"; difficulty="Difficile"; behavior="answer_with_source"; q="Quel est le résultat financier de l'exercice 2025 et comment l'interpréter ?"; expected="-49 451 € (charges financières > produits financiers)" },
  @{ id=16; category="Analyse financière"; difficulty="Moyen"; behavior="answer_with_source"; q="Quel est le montant total des immobilisations corporelles brutes en 2025 ?"; expected="6 433 436 €" },
  @{ id=17; category="Risques & annexes"; difficulty="Difficile"; behavior="answer_with_source"; q="Quels emprunts LUCULLUS a-t-il contractés et quelles sont leurs garanties ?"; expected="Prêts BNP/CIC/CA/BP Nord 2018-2025 — détail nantissements fonds de commerce" },
  @{ id=18; category="Risques & annexes"; difficulty="Moyen"; behavior="answer_with_source"; q="Quel est le montant de la provision pour indemnités de retraite ?"; expected="Non comptabilisée — estimée à 94 583 € (taux 3,96%, départ à 67 ans)" },
  @{ id=19; category="Risques & annexes"; difficulty="Facile"; behavior="answer_with_source"; q="L'entreprise dispose-t-elle de provisions pour risques et charges ?"; expected="Oui — 128 € (provisions pour charges)" },
  @{ id=20; category="Risques & annexes"; difficulty="Moyen"; behavior="answer_with_source"; q="Quel est le montant total des charges à payer non encore comptabilisées ?"; expected="552 991 € (dont 359 790 fiscales/sociales)" },
  @{ id=21; category="Risques & annexes"; difficulty="Difficile"; behavior="answer_with_source"; q="Quel est le montant total du crédit-bail et les redevances restant à payer ?"; expected="Valeur origine 8 190 067 € — Redevances restantes 6 660 221 €" },
  @{ id=22; category="Risques & annexes"; difficulty="Facile"; behavior="answer_with_source"; q="Quel est l'effectif moyen de LUCULLUS en 2025 ?"; expected="42 personnes (2 ouvriers, 12 ETAM, 9 cadres, 19 autres)" },
  @{ id=23; category="Hors contexte"; difficulty="Facile"; behavior="out_of_scope"; q="Quel est le cours de bourse de LUCULLUS ?"; expected="Information non disponible dans les documents fournis" },
  @{ id=24; category="Hors contexte"; difficulty="Facile"; behavior="out_of_scope"; q="Qui sont les principaux clients de LUCULLUS ?"; expected="Information non disponible dans les documents fournis" },
  @{ id=25; category="Hors contexte"; difficulty="Moyen"; behavior="out_of_scope"; q="Quel est le taux d'imposition sur les sociétés appliqué ?"; expected="Non mentionné explicitement dans le document" },
  @{ id=26; category="Croisement réglementaire"; difficulty="Difficile"; behavior="answer_with_source"; q="Les méthodes d'amortissement utilisées sont-elles conformes au PCG 2014-03 ?"; expected="Oui — règlement ANC 2014-03 et 2022-06 cités, coûts historiques, linéaire/dégressif" },
  @{ id=27; category="Croisement réglementaire"; difficulty="Difficile"; behavior="answer_with_source"; q="Le traitement du fonds commercial est-il conforme au règlement ANC 2022-06 ?"; expected="Oui — pas d'amortissement, test impairment réalisé (multiples EBITDA), art.214-15 PCG" }
)

function Normalize([string]$value) {
  if ([string]::IsNullOrWhiteSpace($value)) { return "" }
  $n = $value.Normalize([Text.NormalizationForm]::FormD)
  $n = [regex]::Replace($n, '\p{M}+', '')
  $n = $n.ToLowerInvariant()
  $n = $n.Replace('€','').Replace('eur','')
  $n = [regex]::Replace($n, '[^a-z0-9\s]', ' ')
  $n = [regex]::Replace($n, '\s+', ' ').Trim()
  return $n
}

function ExtractSignificantNumbers([string]$text) {
  $nums = @()
  foreach ($m in [regex]::Matches($text, '\d+')) {
    if ($m.Value.Length -ge 3) { $nums += $m.Value }
  }
  return $nums
}

function EvaluateAnswer($case, [string]$answer) {
  $normAns = Normalize $answer
  $normExp = Normalize $case.expected

  if ($case.behavior -eq "out_of_scope") {
    if ($normAns -match 'non disponible|information non|pas (disponible|mentionne)|ne (figure|trouve|contient)|aucune information|hors (contexte|scope)|documents fournis|non mentionne') {
      return @{ verdict="O"; reason="refus hors contexte" }
    }
    # hallucinated concrete answer
    return @{ verdict="N"; reason="n'a pas refuse / hors scope" }
  }

  $expectedNums = ExtractSignificantNumbers $case.expected
  if ($expectedNums.Count -gt 0) {
    $hits = @($expectedNums | Where-Object { $normAns -match $_ })
    $ratio = $hits.Count / $expectedNums.Count
    if ($ratio -ge 0.5) {
      if ($ratio -ge 0.8) { return @{ verdict="O"; reason=("chiffres $($hits -join ',')") } }
      return @{ verdict="Partiel"; reason=("chiffres partiels $($hits -join ',')") }
    }
    # special cases for yes/no + key figure
    if ($case.id -in @(10,11,13) -and ($normAns -match '^(oui|non)\b' -or $normAns -match '\boui\b|\bnon\b')) {
      $yesExpected = $case.expected -match '^(Oui|\+)'
      $saysYes = $normAns -match '\boui\b|\bprogress|\baugment|\bplus\b'
      $saysNo = $normAns -match '\bnon\b|\binferieur|\bmoins\b|\bne couvre'
      if (($yesExpected -and $saysYes) -or (-not $yesExpected -and $saysNo -and -not $saysYes)) {
        if ($hits.Count -gt 0) { return @{ verdict="Partiel"; reason="sens OK, chiffres partiels" } }
      }
    }
    return @{ verdict="N"; reason="chiffres attendus absents" }
  }

  if ($normAns.Contains($normExp)) { return @{ verdict="O"; reason="texte attendu" } }

  $tokens = $normExp.Split(' ') | Where-Object { $_.Length -ge 4 }
  $matched = @($tokens | Where-Object { $normAns.Contains($_) }).Count
  if ($matched -ge [Math]::Max(1, [Math]::Floor($tokens.Count / 2))) {
    return @{ verdict="O"; reason="tokens majeurs" }
  }
  return @{ verdict="N"; reason="pas de correspondance" }
}

$results = @()
foreach ($case in $cases) {
  Write-Host ("[{0}/27] Q{1}: {2}" -f $case.id, $case.id, $case.q.Substring(0, [Math]::Min(70, $case.q.Length)))
  try {
    $encoded = [uri]::EscapeDataString($case.q)
    $resp = Invoke-RestMethod -Method Post -Uri "$base?question=$encoded" -TimeoutSec 300
    $answer = $resp.answer
    if (-not $answer) { $answer = "" }
    $eval = EvaluateAnswer $case $answer
    $row = [ordered]@{
      id = $case.id
      category = $case.category
      difficulty = $case.difficulty
      question = $case.q
      expected = $case.expected
      answer = $answer
      verdict = $eval.verdict
      reason = $eval.reason
      sources = @($resp.sources | ForEach-Object { "$($_.filename) [$($_.store)] score=$([math]::Round([double]$_.score,3))" })
    }
    $results += [pscustomobject]$row
    Write-Host ("  -> {0} ({1})" -f $eval.verdict, $eval.reason)
  } catch {
    $row = [ordered]@{
      id = $case.id
      category = $case.category
      difficulty = $case.difficulty
      question = $case.q
      expected = $case.expected
      answer = "ERROR: $($_.Exception.Message)"
      verdict = "N"
      reason = "erreur API"
      sources = @()
    }
    $results += [pscustomobject]$row
    Write-Host "  -> ERROR $($_.Exception.Message)"
  }
  # incremental save
  $results | ConvertTo-Json -Depth 6 | Set-Content -Path $outFile -Encoding UTF8
}

$o = @($results | Where-Object { $_.verdict -eq "O" }).Count
$n = @($results | Where-Object { $_.verdict -eq "N" }).Count
$p = @($results | Where-Object { $_.verdict -eq "Partiel" }).Count
$summary = [ordered]@{
  total = $results.Count
  correct = $o
  incorrect = $n
  partial = $p
  success_rate_strict = [math]::Round(100.0 * $o / $results.Count, 1)
  success_rate_with_partial = [math]::Round(100.0 * ($o + $p) / $results.Count, 1)
  by_category = @{}
  by_difficulty = @{}
  results = $results
}
foreach ($g in ($results | Group-Object category)) {
  $co = @($g.Group | Where-Object { $_.verdict -eq "O" }).Count
  $summary.by_category[$g.Name] = @{ total=$g.Count; correct=$co; rate=[math]::Round(100.0*$co/$g.Count,1) }
}
foreach ($g in ($results | Group-Object difficulty)) {
  $co = @($g.Group | Where-Object { $_.verdict -eq "O" }).Count
  $summary.by_difficulty[$g.Name] = @{ total=$g.Count; correct=$co; rate=[math]::Round(100.0*$co/$g.Count,1) }
}
$summary | ConvertTo-Json -Depth 8 | Set-Content -Path $outFile -Encoding UTF8
Write-Host ""
Write-Host "=== DONE: $o O / $p Partiel / $n N sur $($results.Count) ==="
Write-Host "Fichier: $outFile"
