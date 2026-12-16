# Validation Experiment Tracker

**Experiment**: PassVault-BT Market Validation
**Start Date**: 2025-01-XX
**Status**: NOT_STARTED

---

## Hipótesis a Validar

| ID | Hipótesis | Métrica | Umbral GO |
|----|-----------|---------|-----------|
| H1 | Existe demanda real de password manager con auto-tipo Bluetooth en Latam/ES | Signups beta | ≥50 en 14 días |
| H2 | Usuarios pagan $29-39 lifetime por auto-tipo Bluetooth offline | Pre-orders confirmados | ≥10 "SÍ" a $29 Early Bird |
| H3 | Auto-tipo funciona reliably en 3 sitios principales (GitHub, Google, Banco) | Success rate | ≥95% |
| H4 | Bluetooth HID estable ≥30 min sin desconexión | Stability | ≥90% sesiones |

---

## Fase 1: Research Comunidades (Días 1-2)

### Target Communities (ES/Latam)

| # | Comunidad | Plataforma | Members | Activity | Status |
|---|-----------|------------|---------|----------|--------|
| 1 | r/privacyES | Reddit | ~15k | Alta | ☐ |
| 2 | r/selfhosted | Reddit | ~500k | Alta | ☐ |
| 3 | r/Argentina | Reddit | ~300k | Alta | ☐ |
| 4 | r/Mexico | Reddit | ~400k | Alta | ☐ |
| 5 | r/Chile | Reddit | ~200k | Alta | ☐ |
| 6 | Seguridad Informática | Telegram | ~10k | Media | ☐ |
| 7 | Privacy & Security ES | Telegram | ~5k | Media | ☐ |
| 8 | Forobeta - Seguridad | Forobeta | ~50k | Media | ☐ |
| 9 | r/Bitwarden | Reddit | ~80k | Alta | ☐ |
| 10 | r/KeePass | Reddit | ~30k | Media | ☐ |

### Research Template
```csv
community,platform,members,activity_level,top_pains,tools_paid,url
r/privacyES,Reddit,15000,high,"cloud sync, subscription, breach","Bitwarden, 1Password","https://reddit.com/r/privacyES"
```

### Output: `communities.csv`

---

## Fase 2: Landing Page (Día 3)

### Copy Framework
```
HEADLINE: "Auto-tipo Bluetooth: Tu teléfono escribe contraseñas en tu PC"
SUBHEAD: "Sin cloud. Sin suscripción. $39 de por vida. Funciona en BIOS, login, VMs."
CTA: "Quiero beta gratis →"
FORM: Email + "¿Qué sitio usas más para auto-tipo?" (GitHub, Google, Banco, AWS, Otro)
TRUST: "Basado en Authorizer (F-Droid) + OpenHID protocol. Crypto: Argon2id + XChaCha20."
```

### Technical
- Platform: Carrd.co (free) O GitHub Pages + HTML estático
- Analytics: Umami self-hosted (Railway free) O Plausible free tier
- Form: Netlify Forms O Formspree free tier O Google Forms

### Output: `landing_live_url`

---

## Fase 3: Distribución Orgánica (Días 4-10)

### Post Template (Regla 80/20)
```
Título: "Construí un password manager que escribe tus contraseñas por Bluetooth"

Cuerpo:
Llevo tiempo frustrado con gestores cloud (suscripciones, brechas, clipboard).
Hice PassVault-BT: tu teléfono Android se empareja como teclado Bluetooth
y escribe usuario/contraseña/2FA en CUALQUIER PC (Windows/Linux/Mac/BIOS/VMs).

Características:
✅ 100% offline — tus datos nunca salen del teléfono
✅ Auto-tipo: {USERNAME}{TAB}{PASSWORD}{ENTER} configurable
✅ TOTP integrado (códigos 2FA)
✅ Import 1Password/Bitwarden/KeePass/CSV 1-clic
✅ Argon2id + XChaCha20 (resistente a IA cracking)
✅ $39 lifetime — sin suscripciones, sin cloud

Busco 30 beta testers gratis a cambio de feedback.
¿Interesa? → [Link landing]

#passwordmanager #bluetooth #privacy #opensource #android
```

### Tracking
```csv
date,community,post_url,signups,comments,sentiment
2025-01-XX,r/privacyES,https://reddit.com/...,12,5,positive
```

### Output: `signups.csv`

---

## Fase 4: Validación Precio (Días 11-14)

### Email Sequence
```
Email 1 (Día 11): "Gracias por unirte a la beta de PassVault-BT"
  - Link APK debug (GitHub Releases)
  - Instrucciones emparejamiento Bluetooth
  - Formulario feedback (Google Forms)

Email 2 (Día 12): "¿Cómo fue tu primer auto-tipo?"
  - Preguntas específicas: éxito/fallo, sitio, latencia
  - Link a feedback form

Email 3 (Día 13): "Early Bird $29 — 20 plazas"
  - "Responde SÍ si quieres comprar lifetime $29 (vs $39 final)"
  - Pago: USDC en Polygon (dirección wallet) O Gumroad test mode

Email 4 (Día 14): "Último día Early Bird"
  - Urgency real (plazas limitadas)
  - Cierre experimento
```

### Pre-order Tracking
```csv
email,confirmed,amount,currency,date,source
user@example.com,YES,29,USDC,2025-01-XX,landing
```

### Output: `preorders.csv`

---

## Fase 5: Decisión (Día 14)

### Decision Matrix

| Métrica | Valor | Umbral | Resultado |
|---------|-------|--------|-----------|
| Comunidades investigadas | X | ≥8 | ☐ PASS / ☐ FAIL |
| Signups beta | X | ≥50 | ☐ PASS / ☐ FAIL |
| Pre-orders confirmados | X | ≥10 | ☐ PASS / ☐ FAIL |
| Auto-type success rate (beta feedback) | X% | ≥95% | ☐ PASS / ☐ FAIL |
| Bluetooth stability | X% | ≥90% | ☐ PASS / ☐ FAIL |

### Decision Rules
- **GO**: ≥4/5 PASS + ≥10 pre-orders → Build MVP (8-10 semanas)
- **PIVOT**: <10 pre-orders PERO ≥30 signups + feedback positivo → Pivot a Voice Clone Toolkit (mismo stack)
- **ABANDON**: <20 signups O feedback mayormente negativo → Document learnings, archivo

### Output: `decision.md`

---

## Templates

### `communities.csv`
```csv
community,platform,members,activity_level,top_pains,tools_paid,url,notes
```

### `signups.csv`
```csv
timestamp,email,feature_request,source_community,utm_source,utm_medium,utm_campaign
```

### `preorders.csv`
```csv
timestamp,email,confirmed,amount,currency,tx_hash,source
```

### `decision.md`
```markdown
# Decision: GO / PIVOT / ABANDON

## Date: 2025-01-XX

## Metrics
| Metric | Value | Threshold | Pass |
|--------|-------|-----------|------|
| Communities researched | X | ≥8 | ☐ |
| Beta signups | X | ≥50 | ☐ |
| Pre-orders confirmed | X | ≥10 | ☐ |
| Auto-type success rate | X% | ≥95% | ☐ |
| Bluetooth stability | X% | ≥90% | ☐ |

## Qualitative Feedback
- Top requested features:
- Top complaints:
- Willingness to pay signals:

## Decision: [GO / PIVOT / ABANDON]

## Rationale
[Explanation]

## Next Steps
- If GO: Sprint planning MVP (8-10 weeks)
- If PIVOT: Repeat experiment for Voice Clone Toolkit
- If ABANDON: Archive, document learnings
```

---

## Risk Mitigation

| Risk | Probability | Impact | Mitigation |
|------|-------------|--------|------------|
| Low signup rate | Media | Alto | Pivot to Voice Clone Toolkit (Musa TTS validates $299) |
| Bluetooth instability | Alta | Medio | Document known issues; fallback WebSocket sync |
| Negative feedback (security) | Baja | Alto | Publish threat model; open source core |
| Platform policy (Google Play) | Media | Medio | Distribute via F-Droid, GitHub Releases, APK directo |
| Competitor launches similar | Baja | Medio | First-mover + open source + lifetime model |

---

*Updated: 2025-01-XX | Next review: Day 14*