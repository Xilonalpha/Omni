package com.chemscanner.omniscient.ui

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dagger.hilt.android.AndroidEntryPoint

data class Element(
    val symbol: String,
    val name: String,
    val number: Int,
    val weight: Double,
    val category: String,
    val color: Color,
    val state: String
)

@AndroidEntryPoint
class PeriodicTableActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PeriodicTableScreen(onBack = { finish() })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeriodicTableScreen(onBack: () -> Unit) {
    val allElements = remember { getFullPeriodicElements() }
    var searchQuery by remember { mutableStateOf("") }
    var selectedElement by remember { mutableStateOf<Element?>(null) }
    val sheetState = rememberModalBottomSheetState()
    var showSheet by remember { mutableStateOf(false) }

    val filteredElements = remember(searchQuery, allElements) {
        val q = searchQuery.trim()
        if (q.isBlank()) allElements
        else allElements.filter {
            it.symbol.contains(q, ignoreCase = true) ||
                it.name.contains(q, ignoreCase = true) ||
                it.number.toString() == q ||
                it.category.contains(q, ignoreCase = true)
        }
    }

    val backgroundGradient = Brush.verticalGradient(
        colors = listOf(Color(0xFF04090B), Color(0xFF0D1B1E))
    )

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "TABEL PERIODIC IUPAC",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.5.sp
                            )
                        )
                        Text("${filteredElements.size} / ${allElements.size} elemente", color = Color.Cyan, fontSize = 10.sp)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("periodic_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Înapoi", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = Color.White
                )
            )
        },
        containerColor = Color(0xFF04090B)
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundGradient)
                .padding(padding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Caută simbol, nume sau Z (ex: Au, 79, Oxigen)", color = Color.Gray, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color.Cyan) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Cyan,
                        unfocusedBorderColor = Color.DarkGray,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = Color.Cyan
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .testTag("periodic_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    LegendItem("Alcaline", Color(0xFFFF5252))
                    LegendItem("Tranziție", Color(0xFFFFEA00))
                    LegendItem("Non-metale", Color(0xFF00E5FF))
                    LegendItem("Gaze Nobile", Color(0xFFE040FB))
                }

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(62.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(filteredElements, key = { it.number }) { element ->
                        ElementCardSmall(element) {
                            selectedElement = element
                            showSheet = true
                        }
                    }
                }
            }

            if (showSheet && selectedElement != null) {
                ModalBottomSheet(
                    onDismissRequest = { showSheet = false },
                    sheetState = sheetState,
                    containerColor = Color(0xFF162C3A),
                    contentColor = Color.White
                ) {
                    ElementDetailContent(selectedElement!!)
                }
            }
        }
    }
}

@Composable
fun ElementDetailContent(element: Element) {
    Column(modifier = Modifier.padding(24.dp).padding(bottom = 36.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                modifier = Modifier.size(80.dp),
                color = element.color.copy(alpha = 0.12f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(2.dp, element.color)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(element.symbol, fontSize = 32.sp, fontWeight = FontWeight.Black, color = element.color)
                }
            }
            Spacer(Modifier.width(20.dp))
            Column {
                Text(element.name.uppercase(), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                Text(element.category, color = element.color, fontSize = 14.sp)
            }
        }

        Spacer(Modifier.height(22.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            DetailInfo("NUMĂR ATOMIC (Z)", element.number.toString())
            DetailInfo("MASĂ ATOMICĂ (u)", element.weight.toString())
        }

        Spacer(Modifier.height(16.dp))
        DetailInfo("STARE DE AGREGARE (STP)", element.state)
    }
}

@Composable
fun DetailInfo(label: String, value: String) {
    Column {
        Text(label, color = Color.Gray, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(value, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun ElementCardSmall(element: Element, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .aspectRatio(1f)
            .clickable { onClick() },
        color = element.color.copy(alpha = 0.08f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, element.color.copy(alpha = 0.25f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(element.symbol, color = element.color, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(
                element.number.toString(),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp),
                fontSize = 8.sp,
                color = Color.LightGray
            )
        }
    }
}

@Composable
fun LegendItem(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(8.dp).background(color, CircleShape))
        Spacer(Modifier.width(4.dp))
        Text(label, color = Color.Gray, fontSize = 10.sp)
    }
}

private val C_NONMETAL = Color(0xFF00E5FF)
private val C_NOBLE = Color(0xFFE040FB)
private val C_ALKALI = Color(0xFFFF5252)
private val C_ALK_EARTH = Color(0xFFFFAB40)
private val C_METALLOID = Color(0xFF00E676)
private val C_HALOGEN = Color(0xFFFFD600)
private val C_TRANSITION = Color(0xFFFFEA00)
private val C_POST = Color(0xFF40C4FF)
private val C_LANTH = Color(0xFFFF80AB)
private val C_ACTIN = Color(0xFFD4E157)

fun getFullPeriodicElements(): List<Element> = listOf(
    Element("H", "Hidrogen", 1, 1.008, "Non-metal", C_NONMETAL, "Gaz"),
    Element("He", "Heliu", 2, 4.0026, "Gaz Nobil", C_NOBLE, "Gaz"),
    Element("Li", "Litiu", 3, 6.94, "Metal Alcalin", C_ALKALI, "Solid"),
    Element("Be", "Beriliu", 4, 9.0122, "Metal Alcalino-pământos", C_ALK_EARTH, "Solid"),
    Element("B", "Bor", 5, 10.81, "Metaloid", C_METALLOID, "Solid"),
    Element("C", "Carbon", 6, 12.011, "Non-metal", C_NONMETAL, "Solid"),
    Element("N", "Azot", 7, 14.007, "Non-metal", C_NONMETAL, "Gaz"),
    Element("O", "Oxigen", 8, 15.999, "Non-metal", C_NONMETAL, "Gaz"),
    Element("F", "Fluor", 9, 18.998, "Halogen", C_HALOGEN, "Gaz"),
    Element("Ne", "Neon", 10, 20.180, "Gaz Nobil", C_NOBLE, "Gaz"),
    Element("Na", "Sodiu", 11, 22.990, "Metal Alcalin", C_ALKALI, "Solid"),
    Element("Mg", "Magneziu", 12, 24.305, "Metal Alcalino-pământos", C_ALK_EARTH, "Solid"),
    Element("Al", "Aluminiu", 13, 26.982, "Metal post-tranziție", C_POST, "Solid"),
    Element("Si", "Siliciu", 14, 28.085, "Metaloid", C_METALLOID, "Solid"),
    Element("P", "Fosfor", 15, 30.974, "Non-metal", C_NONMETAL, "Solid"),
    Element("S", "Sulf", 16, 32.06, "Non-metal", C_NONMETAL, "Solid"),
    Element("Cl", "Clor", 17, 35.45, "Halogen", C_HALOGEN, "Gaz"),
    Element("Ar", "Argon", 18, 39.948, "Gaz Nobil", C_NOBLE, "Gaz"),
    Element("K", "Potasiu", 19, 39.098, "Metal Alcalin", C_ALKALI, "Solid"),
    Element("Ca", "Calciu", 20, 40.078, "Metal Alcalino-pământos", C_ALK_EARTH, "Solid"),
    Element("Sc", "Scandiu", 21, 44.956, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Ti", "Titan", 22, 47.867, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("V", "Vanadiu", 23, 50.942, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Cr", "Crom", 24, 51.996, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Mn", "Mangan", 25, 54.938, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Fe", "Fier", 26, 55.845, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Co", "Cobalt", 27, 58.933, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Ni", "Nichel", 28, 58.693, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Cu", "Cupru", 29, 63.546, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Zn", "Zinc", 30, 65.38, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Ga", "Galiu", 31, 69.723, "Metal post-tranziție", C_POST, "Solid"),
    Element("Ge", "Germaniu", 32, 72.630, "Metaloid", C_METALLOID, "Solid"),
    Element("As", "Arsen", 33, 74.922, "Metaloid", C_METALLOID, "Solid"),
    Element("Se", "Seleniu", 34, 78.971, "Non-metal", C_NONMETAL, "Solid"),
    Element("Br", "Brom", 35, 79.904, "Halogen", C_HALOGEN, "Lichid"),
    Element("Kr", "Kripton", 36, 83.798, "Gaz Nobil", C_NOBLE, "Gaz"),
    Element("Rb", "Rubidiu", 37, 85.468, "Metal Alcalin", C_ALKALI, "Solid"),
    Element("Sr", "Stronțiu", 38, 87.62, "Metal Alcalino-pământos", C_ALK_EARTH, "Solid"),
    Element("Y", "Ytriu", 39, 88.906, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Zr", "Zirconiu", 40, 91.224, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Nb", "Niobiu", 41, 92.906, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Mo", "Molibden", 42, 95.95, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Tc", "Technețiu", 43, 98.0, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Ru", "Ruteniu", 44, 101.07, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Rh", "Rodiu", 45, 102.91, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Pd", "Paladiu", 46, 106.42, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Ag", "Argint", 47, 107.87, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Cd", "Cadmiu", 48, 112.41, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("In", "Indiu", 49, 114.82, "Metal post-tranziție", C_POST, "Solid"),
    Element("Sn", "Staniu", 50, 118.71, "Metal post-tranziție", C_POST, "Solid"),
    Element("Sb", "Stibiu", 51, 121.76, "Metaloid", C_METALLOID, "Solid"),
    Element("Te", "Telur", 52, 127.60, "Metaloid", C_METALLOID, "Solid"),
    Element("I", "Iod", 53, 126.90, "Halogen", C_HALOGEN, "Solid"),
    Element("Xe", "Xenon", 54, 131.29, "Gaz Nobil", C_NOBLE, "Gaz"),
    Element("Cs", "Cesiu", 55, 132.91, "Metal Alcalin", C_ALKALI, "Solid"),
    Element("Ba", "Bariu", 56, 137.33, "Metal Alcalino-pământos", C_ALK_EARTH, "Solid"),
    Element("La", "Lantan", 57, 138.91, "Lantanid", C_LANTH, "Solid"),
    Element("Ce", "Ceriu", 58, 140.12, "Lantanid", C_LANTH, "Solid"),
    Element("Pr", "Praseodim", 59, 140.91, "Lantanid", C_LANTH, "Solid"),
    Element("Nd", "Neodim", 60, 144.24, "Lantanid", C_LANTH, "Solid"),
    Element("Pm", "Promețiu", 61, 145.0, "Lantanid", C_LANTH, "Solid"),
    Element("Sm", "Samariu", 62, 150.36, "Lantanid", C_LANTH, "Solid"),
    Element("Eu", "Europiu", 63, 151.96, "Lantanid", C_LANTH, "Solid"),
    Element("Gd", "Gadoliniu", 64, 157.25, "Lantanid", C_LANTH, "Solid"),
    Element("Tb", "Terbiu", 65, 158.93, "Lantanid", C_LANTH, "Solid"),
    Element("Dy", "Disprosiu", 66, 162.50, "Lantanid", C_LANTH, "Solid"),
    Element("Ho", "Holmiu", 67, 164.93, "Lantanid", C_LANTH, "Solid"),
    Element("Er", "Erbiu", 68, 167.26, "Lantanid", C_LANTH, "Solid"),
    Element("Tm", "Tuliu", 69, 168.93, "Lantanid", C_LANTH, "Solid"),
    Element("Yb", "Yterbiu", 70, 173.05, "Lantanid", C_LANTH, "Solid"),
    Element("Lu", "Lutețiu", 71, 174.97, "Lantanid", C_LANTH, "Solid"),
    Element("Hf", "Hafniu", 72, 178.49, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Ta", "Tantal", 73, 180.95, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("W", "Wolfram", 74, 183.84, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Re", "Reniu", 75, 186.21, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Os", "Osmiu", 76, 190.23, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Ir", "Iridiu", 77, 192.22, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Pt", "Platină", 78, 195.08, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Au", "Aur", 79, 196.97, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Hg", "Mercur", 80, 200.59, "Metal de tranziție", C_TRANSITION, "Lichid"),
    Element("Tl", "Taliu", 81, 204.38, "Metal post-tranziție", C_POST, "Solid"),
    Element("Pb", "Plumb", 82, 207.2, "Metal post-tranziție", C_POST, "Solid"),
    Element("Bi", "Bismut", 83, 208.98, "Metal post-tranziție", C_POST, "Solid"),
    Element("Po", "Poloniu", 84, 209.0, "Metal post-tranziție", C_POST, "Solid"),
    Element("At", "Astatin", 85, 210.0, "Halogen", C_HALOGEN, "Solid"),
    Element("Rn", "Radon", 86, 222.0, "Gaz Nobil", C_NOBLE, "Gaz"),
    Element("Fr", "Franciu", 87, 223.0, "Metal Alcalin", C_ALKALI, "Solid"),
    Element("Ra", "Radiu", 88, 226.0, "Metal Alcalino-pământos", C_ALK_EARTH, "Solid"),
    Element("Ac", "Actiniu", 89, 227.0, "Actinid", C_ACTIN, "Solid"),
    Element("Th", "Toriu", 90, 232.04, "Actinid", C_ACTIN, "Solid"),
    Element("Pa", "Protactiniu", 91, 231.04, "Actinid", C_ACTIN, "Solid"),
    Element("U", "Uraniu", 92, 238.03, "Actinid", C_ACTIN, "Solid"),
    Element("Np", "Neptuniu", 93, 237.0, "Actinid", C_ACTIN, "Solid"),
    Element("Pu", "Plutoniu", 94, 244.0, "Actinid", C_ACTIN, "Solid"),
    Element("Am", "Americiu", 95, 243.0, "Actinid", C_ACTIN, "Solid"),
    Element("Cm", "Curiu", 96, 247.0, "Actinid", C_ACTIN, "Solid"),
    Element("Bk", "Berkeliu", 97, 247.0, "Actinid", C_ACTIN, "Solid"),
    Element("Cf", "Californiu", 98, 251.0, "Actinid", C_ACTIN, "Solid"),
    Element("Es", "Einsteiniu", 99, 252.0, "Actinid", C_ACTIN, "Solid"),
    Element("Fm", "Fermiu", 100, 257.0, "Actinid", C_ACTIN, "Solid"),
    Element("Md", "Mendeleeviu", 101, 258.0, "Actinid", C_ACTIN, "Solid"),
    Element("No", "Nobeliu", 102, 259.0, "Actinid", C_ACTIN, "Solid"),
    Element("Lr", "Lawrenciu", 103, 266.0, "Actinid", C_ACTIN, "Solid"),
    Element("Rf", "Rutherfordiu", 104, 267.0, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Db", "Dubniu", 105, 268.0, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Sg", "Seaborgiu", 106, 269.0, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Bh", "Bohriu", 107, 270.0, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Hs", "Hassiu", 108, 277.0, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Mt", "Meitneriu", 109, 278.0, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Ds", "Darmstadtiu", 110, 281.0, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Rg", "Roentgeniu", 111, 282.0, "Metal de tranziție", C_TRANSITION, "Solid"),
    Element("Cn", "Coperniciu", 112, 285.0, "Metal de tranziție", C_TRANSITION, "Lichid/Gaz"),
    Element("Nh", "Nihoniu", 113, 286.0, "Metal post-tranziție", C_POST, "Solid"),
    Element("Fl", "Fleroviu", 114, 289.0, "Metal post-tranziție", C_POST, "Solid"),
    Element("Mc", "Moscoviu", 115, 290.0, "Metal post-tranziție", C_POST, "Solid"),
    Element("Lv", "Livermoriu", 116, 293.0, "Metal post-tranziție", C_POST, "Solid"),
    Element("Ts", "Tennessin", 117, 294.0, "Halogen", C_HALOGEN, "Solid"),
    Element("Og", "Oganesson", 118, 294.0, "Gaz Nobil", C_NOBLE, "Solid/Gaz")
)
