# Send 24 synthetic records to a running local LogScope instance.
foreach ($i in 1..24) {
  $fail = ($i % 6 -eq 0)
  $event = @{
    id = [guid]::NewGuid().ToString()
    service = if ($i % 2 -eq 0) {'catalog'} else {'search'}
    route = '/products'
    status = if ($fail) {503} else {200}
    ms = if ($fail) {920} else {32 + $i}
    detail = if ($fail) {'Upstream unavailable'} else {'OK'}
  }
  Invoke-RestMethod -Uri 'http://127.0.0.1:8282/api/events' -Method Post -ContentType 'application/json' -Body ($event | ConvertTo-Json)
}
