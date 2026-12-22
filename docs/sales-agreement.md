# Sales agreement auto-fill

The shop server fills Country ATV & Cycle's Powersports Vehicle Sales Agreement with a unit's details.

`GET /units/{id}/sales-agreement` (any signed-in phone) returns the 3-page PDF, shown inline, named like `sales-agreement-2025-Honda-CRF450R.pdf`. Each request is recorded in the audit log as `unit.sales_agreement`.

In the app, a unit's screen has **Print the sales agreement** (hidden for retired units). It downloads the PDF into the phone's exports folder (deleted after a day, or when someone else signs in) and opens the share sheet, where the person picks a printer or another app. A unit that is only on the phone so far gets "The shop system doesn't have this unit yet".

The blank form is `server/src/main/resources/forms/sales-agreement.pdf`. Replace that file to change the form; the field names below must stay.

## What gets filled

| Form field | From |
|---|---|
| `sale_date` | Today in the shop's time zone (Shop settings), MM/DD/YYYY |
| `salesperson` | The signed-in person's name |
| `vehicle_year`, `vehicle_make`, `vehicle_color`, `vehicle_vin` | The unit |
| `vehicle_model` | Model and sub-model |
| `unit_price` | Price, as `8,499.00` (blank when the unit has no price) |
| `type_*` box | Unit type, by the words in its name: ATV, UTV / Side-by-Side, Dirt Bike, Motorcycle, Scooter, E-Bike, Go-Kart, Mini Bike. Snowmobile, Jet Ski and Other tick nothing. |

Everything else stays blank and fillable: buyer, payment, trade-in, warranty election, signatures, and totals.

## Not filled yet, because InScan doesn't record them

Gas / Electric, New / Used (and so the warranty election), Off-Road / Street, Engine / Motor #, Odometer, Hours, Battery voltage and serial, and the delivery documents (Title, MSO, keys). Adding them to check-in would let the server fill them too.
